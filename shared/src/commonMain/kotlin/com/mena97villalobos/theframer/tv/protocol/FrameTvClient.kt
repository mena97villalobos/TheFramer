package com.mena97villalobos.theframer.tv.protocol

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readRemaining
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readString
import kotlin.random.Random
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** How long each step may take. The defaults follow the samsungtvws libraries and the TV's 30 s Allow prompt. */
internal data class FrameTvTimeouts(
    val pairingMillis: Long = 45_000,
    val openMillis: Long = 10_000,
    val requestMillis: Long = 5_000,
    val readyToUseMillis: Long = 15_000,
    val imageAddedMillis: Long = 30_000,
    val preSocketDelayMillis: Long = 1_000,
    val selectMillis: Long = 4_000,
    val listMillis: Long = 10_000,
    /** How long the TV may be silent before it is asked whether it is still there, and how long that may take. */
    val idleMillis: Long = 30_000,
    val probeMillis: Long = 3_000,
    /** How long a look at whether the TV is on may take. */
    val presenceMillis: Long = 3_000,
    /** After a broken transfer, how long to wait for the TV to say why. */
    val refusalMillis: Long = 1_000,
    /** Between the TV's answer to an upload and its word that the picture is in My Photos. */
    val settleMillis: Long = 3_000,
    /** Between two looks at whether the TV switched. */
    val lookAgainMillis: Long = 1_000,
)

@OptIn(ExperimentalUuidApi::class)
private fun randomUuid(): String = Uuid.random().toString()

private const val CONNECTION_ID_BOUND = 1L shl 32

/** A TV answers with about 2 KB. Anything on the network may answer a search, so no more than this is read. */
private const val MAX_DEVICE_INFO_BYTES = 64L * 1024

/**
 * The Frame's local art API: REST device info, pairing on the remote-control channel, and the art channel.
 * [http] must have the WebSockets plugin installed; its engine decides TLS (certificate checks off for the TV only).
 */
internal class FrameTvClient(
    private val http: HttpClient,
    private val d2d: D2dSender,
    val timeouts: FrameTvTimeouts = FrameTvTimeouts(),
    private val newId: () -> String = ::randomUuid,
    private val newConnectionId: () -> Long = { Random.nextLong(0, CONNECTION_ID_BOUND) },
    private val receiver: D2dReceiver = NoD2dReceiver,
) {
    /** GET `/api/v2/` on the TV: no pairing, and nothing shows on its screen. */
    suspend fun deviceInfo(endpoint: TvEndpoint, timeoutMillis: Long = timeouts.openMillis): TvDeviceInfo {
        val body = guardNetwork("the TV at ${endpoint.host}") {
            withTimeoutOrNull(timeoutMillis) {
                // One-off request: a kept-alive connection would sit in the pool until the TV closes it, and the
                // next request (retries are off for the TV) would fail on it with "unexpected end of stream".
                http.prepareGet(endpoint.deviceInfoUrl()) { header(HttpHeaders.Connection, "close") }.execute {
                    it.bodyAsChannel().readRemaining(MAX_DEVICE_INFO_BYTES).readString()
                }
            }
        } ?: throw FrameTvException.Unreachable("the TV at ${endpoint.host}")
        return parseDeviceInfo(body) ?: throw FrameTvException.Protocol("device info has no device")
    }

    /**
     * Pairs on `samsung.remote.control`. With no [storedToken] the TV shows an Allow prompt for about 30 s. Returns
     * the token the TV issued, or [storedToken] when the TV sent none back.
     */
    suspend fun pair(
        endpoint: TvEndpoint,
        storedToken: String?,
        timeoutMillis: Long = timeouts.pairingMillis,
    ): String? {
        val url = endpoint.channelUrl(FrameChannel.REMOTE, encodeClientName(), storedToken)
        val session = openSession(url, endpoint.host)
        val outcome = try {
            withTimeoutOrNull(timeoutMillis) {
                session.firstFrame { it is TvFrame.Connected || it.isRejection() }
            }
        } finally {
            session.closeQuietly()
        }
        return when (outcome) {
            // The token that was just accepted is worth more than one that may belong to another device.
            is TvFrame.Connected -> outcome.token ?: storedToken ?: outcome.strayToken

            TvFrame.Unauthorized -> throw FrameTvException.PairingDenied()

            else -> throw FrameTvException.PairingTimedOut(silent = outcome == null)
        }
    }

    /** Opens the art channel with [token] and waits for `ms.channel.ready`. */
    suspend fun openArt(endpoint: TvEndpoint, token: String?): ArtSession {
        val url = endpoint.channelUrl(FrameChannel.ART, encodeClientName(), token)
        val session = openSession(url, endpoint.host)
        var connected = false
        val outcome = try {
            withTimeoutOrNull(timeouts.openMillis) {
                session.firstFrame { frame ->
                    if (frame is TvFrame.Connected) connected = true
                    frame == TvFrame.Ready || frame.isRejection()
                }
            }
        } catch (e: Throwable) {
            session.closeQuietly()
            throw e
        }
        // A TV that connects but never says ready is used anyway; older firmware may skip it.
        if (outcome == TvFrame.Ready || (outcome == null && connected)) {
            return ArtSession(session, endpoint.host, d2d, timeouts, newId, newConnectionId, receiver)
        }
        session.closeQuietly()
        throw if (outcome == null) FrameTvException.NotReady() else FrameTvException.TokenRejected()
    }

    /** Releases the HTTP client. Open art sessions should be closed first. */
    fun close() {
        http.close()
    }

    /**
     * Opens a channel. Ktor does that in the client's own scope, where cancelling the caller does not reach it, so a
     * channel that opens after the caller gave up is closed here.
     */
    private suspend fun openSession(url: String, host: String): DefaultClientWebSocketSession =
        guardNetwork("the TV at $host") {
            // A Result, because a failed child would cancel the client itself.
            val opening = http.async { runCatching { http.webSocketSession(url) } }
            try {
                opening.await().getOrThrow()
            } catch (e: CancellationException) {
                http.launch { opening.await().getOrNull()?.closeQuietly() }
                throw e
            }
        }
}

/** Runs [block] and turns any I/O failure into [FrameTvException.Unreachable], whose message hides URLs and tokens. */
internal suspend fun <T> guardNetwork(what: String, block: suspend () -> T): T = try {
    block()
} catch (e: FrameTvException) {
    throw e
} catch (e: Exception) {
    // Ktor reports some broken connections as a cancellation. Unless the caller was cancelled, that is a failure.
    currentCoroutineContext().ensureActive()
    throw FrameTvException.Unreachable(what).apply { addSuppressed(e) }
}

private fun TvFrame.isRejection(): Boolean = this == TvFrame.ChannelTimeOut || this == TvFrame.Unauthorized

/** Reads frames until one matches [predicate]. */
internal suspend fun DefaultClientWebSocketSession.firstFrame(predicate: (TvFrame) -> Boolean): TvFrame {
    var frame = nextFrame()
    while (!predicate(frame)) frame = nextFrame()
    return frame
}

/**
 * Reads the next text frame and decodes it. However the channel ends, that is a dropped connection: when the network
 * fails, Ktor throws the I/O error itself here.
 */
internal suspend fun DefaultClientWebSocketSession.nextFrame(): TvFrame {
    while (true) {
        val frame = try {
            incoming.receive()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw FrameTvException.ConnectionLost().apply { addSuppressed(e) }
        }
        if (frame is Frame.Text) parseTvFrame(frame.readText())?.let { return it }
    }
}

/** Closes the channel, also when the caller was cancelled: an open one keeps its socket and its entry on the TV. */
internal suspend fun DefaultClientWebSocketSession.closeQuietly() = withContext(NonCancellable) {
    try {
        close()
    } catch (_: Exception) {
        // Already closed by the TV; nothing left to release.
    }
}
