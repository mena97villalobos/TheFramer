package com.mena97villalobos.theframer.tv.protocol

private const val UNSUPPORTED = "-9"

/** The art API version: `api_version` (2022 and later), then `get_api_version` (2021 and earlier). */
internal suspend fun ArtSession.apiVersion(): String? {
    val modern = try {
        request("api_version")
    } catch (e: FrameTvException.TvError) {
        if (e.code.trim() != UNSUPPORTED) throw e
        null
    }
    return modern?.string("version") ?: request("get_api_version")?.string("version")
}

/** `"on"` or `"off"`, or null when the TV does not answer within [timeoutMillis]. */
internal suspend fun ArtSession.artModeStatus(timeoutMillis: Long = timeouts.requestMillis): String? =
    request("get_artmode_status", timeoutMillis = timeoutMillis)?.string("value")

/**
 * Whether the TV is still at the other end: asks for the art mode, which it answered when the channel opened. A refusal
 * is an answer too. A TV that lost its power or its Wi-Fi closes nothing, so silence here is the only sign of it.
 */
internal suspend fun ArtSession.isAnswering(): Boolean = try {
    request("get_artmode_status", timeoutMillis = timeouts.probeMillis) != null
} catch (_: FrameTvException.TvError) {
    true
} catch (_: FrameTvException.ConnectionLost) {
    false
}
