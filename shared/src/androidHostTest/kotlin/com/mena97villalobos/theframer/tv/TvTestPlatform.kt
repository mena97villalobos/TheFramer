package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts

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

/** A platform with in-memory tokens, no discovery, and [image] for every export path. */
internal class TestPlatform(val image: ByteArray, override val isDebugBuild: Boolean = true) : TvPlatform {
    override val tokens = MemoryTokens()
    var exports: List<KeptExport> = emptyList()

    override fun newClient() = FrameTvClient(
        createTvHttpClient(),
        createD2dSender(),
        // Opening and requests get room for a cold JVM on the shared CI runner (one connect timed out there on
        // 2026-12-20); pairing stays short because pairingTimeoutIsAReadableFailure waits it out.
        FrameTvTimeouts(pairingMillis = 3_000, openMillis = 10_000, requestMillis = 10_000, selectMillis = 1_000),
        receiver = createD2dReceiver(),
    )

    override suspend fun discoverHosts(): List<String> = emptyList()

    override suspend fun readImage(path: String) = image

    override fun imageDateNow() = "2026:12:19 12:00:00"

    override suspend fun keptExports() = exports
}
