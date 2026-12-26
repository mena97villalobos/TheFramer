package com.mena97villalobos.theframer.tv.protocol

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonPrimitive

private const val ON = "on"
private const val OFF = "off"

/** How often the TV is asked whether it switched. With the waits between, that is about as long as it takes. */
private const val LOOKS = 5

/**
 * Turns art mode on or off and returns what the TV says after it: [on] when it switched, the other one when it did not,
 * and null when it does not say. The reply to the request itself does not count: some TVs send none, and one that is
 * still starting ignores the request.
 */
internal suspend fun ArtSession.setArtMode(on: Boolean): Boolean? {
    val fields = mapOf("value" to JsonPrimitive(if (on) ON else OFF))
    request("set_artmode_status", fields, timeoutMillis = timeouts.lookAgainMillis)
    var now = isArtModeOn()
    var looks = 1
    while (now != on && looks < LOOKS) {
        delay(timeouts.lookAgainMillis)
        now = isArtModeOn()
        looks++
    }
    return now
}

/** Whether art mode is on; null when the TV does not say. */
internal suspend fun ArtSession.isArtModeOn(): Boolean? = when (artModeStatus()?.trim()?.lowercase()) {
    ON -> true
    OFF -> false
    else -> null
}

/** The picture art mode shows, or shows next when it is off; null when the TV does not say. */
internal suspend fun ArtSession.currentArtwork(): String? = try {
    request("get_current_artwork")?.string("content_id")?.takeIf { it.isNotBlank() }
} catch (_: FrameTvException.TvError) {
    null
}

private const val FIRST_MEMORY_API_MAJOR = 6

/**
 * How many bytes are free for pictures. Only art API 6 has the request, and older TVs stay silent on one they do not
 * know, so they are not asked: null, as when the TV does not say.
 */
internal suspend fun ArtSession.freeBytes(apiVersion: String?): Long? {
    val major = apiVersion?.substringBefore('.')?.trim()?.toIntOrNull()
    if (major == null || major < FIRST_MEMORY_API_MAJOR) return null
    return try {
        request("get_myphoto_available_memory")?.string("available_memory_byte")?.trim()?.toLongOrNull()
    } catch (_: FrameTvException.TvError) {
        null
    }?.takeIf { it >= 0 }
}
