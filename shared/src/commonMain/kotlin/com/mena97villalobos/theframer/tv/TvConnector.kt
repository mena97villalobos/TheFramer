package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.TvDeviceInfo
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import com.mena97villalobos.theframer.tv.protocol.apiVersion
import com.mena97villalobos.theframer.tv.protocol.artModeStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What an attempt to connect may do. */
internal enum class ConnectMode {
    /**
     * Nobody asked for it: only with a stored pairing, and it stops where the TV would have to ask for Allow. The app
     * hears that a pairing is gone only by trying it. What a Frame of 2026 does with a token it forgot is not known: it
     * may refuse it at once, or put its prompt on the screen until the app gives up, ten seconds later.
     */
    Quiet,

    /** The user asked for it, so the TV may ask to press Allow. */
    Asked,
}

/** Where to connect; [expectedKey] is set when it has to be the TV with that id and no other. */
internal data class TvTarget(val host: String, val plain: Boolean, val expectedKey: String? = null)

/**
 * The id that tells this TV from any other device, or null when there is none to go by: a TV without an id is stored
 * under its address, and the fake TV, the only plain one, has a new id each time it starts.
 */
internal val RememberedTv.lastingKey: String? get() = tvKey.takeIf { it != host && !plain }

/** This TV and no other, where it was the last time. */
internal fun RememberedTv.toTarget() = TvTarget(host, plain, expectedKey = lastingKey)

/** An open connection: the TV, what it says about itself, and its art channel. */
internal class TvConnection(
    val tv: RememberedTv,
    val info: TvDeviceInfo,
    val session: ArtSession,
    val apiVersion: String?,
    val artMode: String?,
)

/** After this long, a TV that was sent a stored token is probably waiting for somebody to press Allow again. */
private const val ALLOW_HINT_MILLIS = 5_000L

/** Finds TVs and opens connections to them: device info, pairing, art channel, version and art mode, in that order. */
internal class TvConnector(
    private val platform: TvPlatform,
    private val endpointFor: (host: String, plain: Boolean) -> TvEndpoint,
) {
    private val lazyClient = lazy { platform.newClient() }

    /** Built on first use and off the caller's thread, because setting up TLS takes a while. */
    private suspend fun client(): FrameTvClient = withContext(Dispatchers.Default) { lazyClient.value }

    /**
     * Connects to [target] and remembers it. [onWait] hears each time the wait changes, with true while somebody has
     * to press Allow on the TV. Fails with a [FrameTvException]; whatever it had opened is closed, also when cancelled.
     */
    suspend fun open(target: TvTarget, mode: ConnectMode, onWait: (needsAllow: Boolean) -> Unit): TvConnection {
        val endpoint = endpointFor(target.host, target.plain)
        onWait(false)
        val info = client().deviceInfo(endpoint)
        val tvKey = info.id?.takeIf { it.isNotBlank() } ?: target.host
        if (target.expectedKey != null && target.expectedKey != tvKey) throw FrameTvException.OtherDevice()
        val name = info.name ?: platform.tokens.lastTv()?.takeIf { it.tvKey == tvKey }?.name
        val tv = RememberedTv(target.host, target.plain, tvKey, name)
        val session = openArt(endpoint, tv, mode, onWait)
        return try {
            describe(tv, info, session)
        } catch (e: Throwable) {
            session.close()
            throw e
        }
    }

    /**
     * Connects to [tv] where it was, or else where the network says it is now: a TV that moved to another address keeps
     * its id. Debug builds never search, which would leave the emulator. When the search does not find it either, the
     * first failure stands.
     */
    suspend fun openKnown(tv: RememberedTv, mode: ConnectMode, onWait: (needsAllow: Boolean) -> Unit): TvConnection =
        try {
            open(tv.toTarget(), mode, onWait)
        } catch (missing: FrameTvException) {
            val away = missing is FrameTvException.Unreachable || missing is FrameTvException.OtherDevice
            val searchable = away && tv.lastingKey != null && !platform.isDebugBuild
            val moved = if (searchable) findAgain(tv) else null
            open(tv.toTarget().copy(host = moved ?: throw missing), mode, onWait)
        }

    /** Opens the art channel with the stored token, and pairs once more from nothing when the TV forgot it. */
    private suspend fun openArt(
        endpoint: TvEndpoint,
        tv: RememberedTv,
        mode: ConnectMode,
        onWait: (Boolean) -> Unit,
    ): ArtSession {
        val stored = platform.tokens.token(tv.tvKey)
        val forgettable = stored != null && mode == ConnectMode.Asked
        return try {
            if (stored == null && mode == ConnectMode.Quiet) throw FrameTvException.TokenRejected()
            openPaired(endpoint, tv, stored, mode, onWait)
        } catch (e: FrameTvException) {
            if (!forgettable || !e.meansNotPaired()) throw e
            openPaired(endpoint, tv, stored = null, mode, onWait)
        }
    }

    private suspend fun openPaired(
        endpoint: TvEndpoint,
        tv: RememberedTv,
        stored: String?,
        mode: ConnectMode,
        onWait: (Boolean) -> Unit,
    ): ArtSession {
        onWait(stored == null)
        val token = pair(endpoint, stored, mode, onWait)
        // Kept before the art channel is tried: if that fails, the Allow just pressed is not lost.
        token?.let { platform.tokens.saveToken(tv.tvKey, it) }
        platform.tokens.rememberTv(tv)
        onWait(false)
        return client().openArt(endpoint, token)
    }

    private suspend fun pair(
        endpoint: TvEndpoint,
        stored: String?,
        mode: ConnectMode,
        onWait: (Boolean) -> Unit,
    ): String? = coroutineScope {
        val asked = mode == ConnectMode.Asked
        val client = client()
        val hint = launch {
            delay(ALLOW_HINT_MILLIS)
            if (asked) onWait(true)
        }
        try {
            client.pair(endpoint, stored, client.timeouts.run { if (asked) pairingMillis else openMillis })
        } catch (e: FrameTvException.PairingTimedOut) {
            // Silence says nothing about the pairing. It is only taken for a forgotten one when somebody is there to
            // press Allow, because a TV may also ignore a token it does not know.
            throw if (e.silent && !asked) FrameTvException.NotReady() else e
        } finally {
            hint.cancel()
        }
    }

    /** Asks for the version and the art mode. A channel that answers neither is of no use: art mode is not up. */
    private suspend fun describe(tv: RememberedTv, info: TvDeviceInfo, session: ArtSession): TvConnection {
        val apiVersion = answer { session.apiVersion() }
        val artMode = answer { session.artModeStatus() }
        if (apiVersion == null && artMode == null) throw FrameTvException.NotReady()
        return TvConnection(tv, info, session, apiVersion?.value, artMode?.value)
    }

    /** What the TV used last says about itself, asked briefly; null when it is not there, or another device is. */
    suspend fun look(tv: RememberedTv): TvDeviceInfo? {
        val client = client()
        return runCatchingTv {
            client.deviceInfo(endpointFor(tv.host, tv.plain), client.timeouts.presenceMillis)
        }.getOrNull()?.takeIf { tv.lastingKey == null || tv.lastingKey == it.id }
    }

    /** Searches the network, then asks each TV it finds about itself. */
    suspend fun search(): List<DiscoveredTv> = coroutineScope {
        val client = client()
        platform.discoverHosts().map { host ->
            async { DiscoveredTv(host, runCatchingTv { client.deviceInfo(endpointFor(host, false)) }.getOrNull()) }
        }.awaitAll()
    }

    /** The address [tv] has now, when the router gave it a new one: found by its id, never by its name. */
    private suspend fun findAgain(tv: RememberedTv): String? = runCatchingTv { search() }.getOrNull()
        ?.firstOrNull { it.info?.id == tv.tvKey && it.host != tv.host }
        ?.host

    /** Releases the HTTP client. Open connections should be closed first. */
    fun close() {
        if (lazyClient.isInitialized()) lazyClient.value.close()
    }
}

/**
 * Runs the [searches] side by side and joins what they found. One that fails does not take the others with it; the
 * failure counts only when none of them could run.
 */
internal suspend fun searchEach(vararg searches: suspend () -> List<String>): List<String> = coroutineScope {
    val results = searches.map { search -> async { runCatchingTv { search() } } }.awaitAll()
    val failures = results.mapNotNull { it.exceptionOrNull() }
    if (failures.size == results.size) throw failures.first()
    results.flatMap { it.getOrDefault(emptyList()) }.distinct()
}

/** A reply, whose [value] is null when the TV refused the question: that is an answer too. */
private class Answer(val value: String?)

private suspend fun answer(ask: suspend () -> String?): Answer? = try {
    ask()?.let(::Answer)
} catch (_: FrameTvException.TvError) {
    Answer(null)
}
