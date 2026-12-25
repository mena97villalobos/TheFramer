package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.TextStore
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.D2dLimits
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.KtorD2dReceiver
import com.mena97villalobos.theframer.tv.protocol.KtorD2dSender
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicInteger

// Longest wait for a state: the fake TV answers in milliseconds, a loaded CI runner can take seconds.
internal const val AWAIT_MILLIS = 30_000L

/** Token storage in memory, for the controller tests. */
internal class MemoryTokens : TvTokenStore {
    val tokens = mutableMapOf<String, String>()
    var last: RememberedTv? = null

    override fun token(tvKey: String) = tokens[tvKey]

    override fun saveToken(tvKey: String, token: String) {
        tokens[tvKey] = token
    }

    override fun forget(tvKey: String, host: String) {
        tokens.remove(tvKey)
        if (last?.host == host) last = null
    }

    override fun lastTv() = last

    override fun rememberTv(tv: RememberedTv) {
        last = tv
    }
}

/** A text file in memory. */
internal class MemoryStore(var text: String? = null) : TextStore {
    override suspend fun read() = text

    override suspend fun write(text: String) {
        this.text = text
    }
}

/**
 * Short waits for what the fake never answers. Opening and requests get room for a cold JVM on the shared CI runner
 * (one connect timed out there on 2026-12-20); pairing stays short because the pairing tests wait it out.
 */
internal val TEST_TIMEOUTS = FrameTvTimeouts(
    pairingMillis = 3_000,
    openMillis = 10_000,
    requestMillis = 10_000,
    preSocketDelayMillis = 50,
    selectMillis = 1_000,
    probeMillis = 1_000,
)

/**
 * A platform with in-memory tokens and [image] for every export path. [found] are the addresses a search answers. The
 * clock moves a second at each upload, as it does between two real ones.
 */
internal class TestPlatform(
    val image: ByteArray,
    override val isDebugBuild: Boolean = true,
    private val timeouts: FrameTvTimeouts = TEST_TIMEOUTS,
    private val limits: D2dLimits = D2dLimits(),
) : TvPlatform {
    override val tokens = MemoryTokens()
    override var localNetworkGranted = true
    override val sends = MemoryStore()
    var exports: List<KeptExport> = emptyList()
    var found: List<String> = emptyList()
    val searches = AtomicInteger()

    /** How long a search takes: until this is completed. */
    var searchEnds: Deferred<Unit> = CompletableDeferred(Unit)
    private val seconds = AtomicInteger()

    override fun newClient() = FrameTvClient(
        createTvHttpClient(),
        KtorD2dSender(TrustAllSocketSecurer, limits),
        timeouts,
        receiver = KtorD2dReceiver(TrustAllSocketSecurer, limits),
    )

    override suspend fun discoverHosts(): List<String> {
        searches.incrementAndGet()
        searchEnds.await()
        return found
    }

    override suspend fun readImage(path: String) = image

    override fun imageDateNow() = "2026:12:19 12:00:%02d".format(seconds.incrementAndGet())

    override fun dayLabel(year: Int, month: Int, day: Int) = "$day/$month/$year"

    override suspend fun keptExports() = exports
}

/** An idle time that makes the app ask the TV whether it is there before every piece of work. */
internal const val ALWAYS_STALE = -1L

/** The names of the art requests the TV got, in order. */
internal fun FakeFrameTv.requestNames(): List<String> =
    synchronized(artRequests) { artRequests.toList() }.mapNotNull { it["request"]?.jsonPrimitive?.content }
