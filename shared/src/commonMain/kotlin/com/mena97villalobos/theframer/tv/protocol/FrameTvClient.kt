package com.mena97villalobos.theframer.tv.protocol

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.withTimeoutOrNull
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
)

@OptIn(ExperimentalUuidApi::class)
private fun randomUuid(): String = Uuid.random().toString()

private const val CONNECTION_ID_BOUND = 1L shl 32

/**
 * The Frame's local art API: REST device info, pairing on the remote-control channel, and the art channel.
 * [http] must have the WebSockets plugin installed; its engine decides TLS (certificate checks off for the TV only).
 */
internal class FrameTvClient(
    private val http: HttpClient,
    private val d2d: D2dSender,
    private val timeouts: FrameTvTimeouts = FrameTvTimeouts(),
    private val newId: () -> String = ::randomUuid,
    private val newConnectionId: () -> Long = { Random.nextLong(0, CONNECTION_ID_BOUND) },
    private val receiver: D2dReceiver = NoD2dReceiver,
) {
    /** GET `/api/v2/` on the TV. */
    suspend fun deviceInfo(endpoint: TvEndpoint): TvDeviceInfo {
        val body = guardNetwork("the TV at ${endpoint.host}") {
            withTimeoutOrNull(timeouts.openMillis) {
                // One-off request: a kept-alive connection would sit in the pool until the TV closes it, and the
                // next request (retries are off for the TV) would fail on it with "unexpected end of stream".
                http.get(endpoint.deviceInfoUrl()) { header(HttpHeaders.Connection, "close") }.bodyAsText()
            }
        } ?: throw FrameTvException.Unreachable("the TV at ${endpoint.host}")
        return parseDeviceInfo(body) ?: throw FrameTvException.Protocol("device info has no device")
    }

    /**
     * Pairs on `samsung.remote.control`. With no [storedToken] the TV shows an Allow prompt for about 30 s. Returns
     * the token the TV issued, or [storedToken] when the TV sent none back.
     */
    suspend fun pair(endpoint: TvEndpoint, storedToken: String?): String? {
        val url = endpoint.channelUrl(FrameChannel.REMOTE, encodeClientName(), storedToken)
        val session = openSession(url, endpoint.host)
        val outcome = try {
            withTimeoutOrNull(timeouts.pairingMillis) {
                session.firstFrame { it is TvFrame.Connected || it.isRejection() }
            }
        } finally {
            session.closeQuietly()
        }
        return when (outcome) {
            is TvFrame.Connected -> outcome.token ?: storedToken
            TvFrame.Unauthorized -> throw FrameTvException.PairingDenied()
            else -> throw FrameTvException.PairingTimedOut()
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
            return ArtSession(session, d2d, timeouts, newId, newConnectionId, receiver)
        }
        session.closeQuietly()
        throw if (outcome == null) FrameTvException.NotReady() else FrameTvException.TokenRejected()
    }

    /** Releases the HTTP client. Open art sessions should be closed first. */
    fun close() {
        http.close()
    }

    private suspend fun openSession(url: String, host: String): DefaultClientWebSocketSession =
        guardNetwork("the TV at $host") { http.webSocketSession(url) }
}

/** Runs [block] and turns any I/O failure into [FrameTvException.Unreachable], whose message hides URLs and tokens. */
internal suspend fun <T> guardNetwork(what: String, block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: FrameTvException) {
    throw e
} catch (e: Exception) {
    throw FrameTvException.Unreachable(what).apply { addSuppressed(e) }
}

private fun TvFrame.isRejection(): Boolean = this == TvFrame.ChannelTimeOut || this == TvFrame.Unauthorized

/** Reads frames until one matches [predicate]. */
internal suspend fun DefaultClientWebSocketSession.firstFrame(predicate: (TvFrame) -> Boolean): TvFrame {
    var frame = nextFrame()
    while (!predicate(frame)) frame = nextFrame()
    return frame
}

/** Reads the next text frame and decodes it; a closed channel is a dropped connection. */
internal suspend fun DefaultClientWebSocketSession.nextFrame(): TvFrame {
    while (true) {
        val frame = try {
            incoming.receive()
        } catch (e: ClosedReceiveChannelException) {
            throw FrameTvException.ConnectionLost().apply { addSuppressed(e) }
        }
        if (frame is Frame.Text) parseTvFrame(frame.readText())?.let { return it }
    }
}

internal suspend fun DefaultClientWebSocketSession.closeQuietly() {
    try {
        close()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Already closed by the TV; nothing left to release.
    }
}
