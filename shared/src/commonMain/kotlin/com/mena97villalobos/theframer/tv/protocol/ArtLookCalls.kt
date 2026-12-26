package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val ON = "on"
private const val OFF = "off"
private const val SLEEP_TIMER = "motion_timer"
private const val ROOM_LIGHT = "brightness_sensor_setting"

/** The settings of art mode that are a number, with the names the TV has for them. */
internal enum class ArtLookSetting(val item: String, val setRequest: String) {
    Brightness("brightness", "set_brightness"),
    ColourTone("color_temperature", "set_color_temperature"),

    /** How much has to move in front of the TV for it to count as somebody being there. */
    MotionSensitivity("motion_sensitivity", "set_motion_sensitivity"),
}

/** Where a setting stands, and the values the TV takes for it. */
internal data class ArtLookValue(val value: Int, val range: IntRange)

/** After how many [minutes] without movement the screen goes off, null for never, and what the TV offers. */
internal data class SleepTimer(val minutes: Int?, val options: List<Int>)

/** The settings of art mode the TV has. One it does not have, or that cannot be read, is missing or null. */
internal data class ArtSettings(
    val look: Map<ArtLookSetting, ArtLookValue> = emptyMap(),
    val sleep: SleepTimer? = null,
    /** Whether the brightness follows the light in the room. */
    val roomLight: Boolean? = null,
) {
    val isEmpty: Boolean get() = look.isEmpty() && sleep == null && roomLight == null
}

/**
 * The settings of art mode. Empty when the TV has none, or refuses the question as TVs before art API 4 do; null when
 * it does not answer at all.
 */
internal suspend fun ArtSession.artSettings(): ArtSettings? = try {
    request("get_artmode_settings")?.let(::parseArtSettings)
} catch (_: FrameTvException.TvError) {
    ArtSettings()
}

/** Sets [setting] to [value]. The TV may do so without a word, so read [artSettings] again to see what it did. */
internal suspend fun ArtSession.setArtLook(setting: ArtLookSetting, value: Int) {
    request(setting.setRequest, mapOf("value" to JsonPrimitive(value)))
}

/** Turns the screen off after [minutes] without movement, or never. As with [setArtLook], read again to see. */
internal suspend fun ArtSession.setSleepTimer(minutes: Int?) {
    request("set_motion_timer", mapOf("value" to JsonPrimitive(minutes?.toString() ?: OFF)))
}

/** Lets the brightness follow the light in the room, or not. As with [setArtLook], read again to see. */
internal suspend fun ArtSession.setRoomLight(follow: Boolean) {
    request("set_brightness_sensor_setting", mapOf("value" to JsonPrimitive(if (follow) ON else OFF)))
}

/** The settings of a `get_artmode_settings` reply: a list in a string, with every number a string too. */
internal fun parseArtSettings(reply: ArtReply): ArtSettings {
    val items = parseNestedArray(reply.body["data"]).orEmpty().mapNotNull { it as? JsonObject }
    fun item(name: String) = items.firstOrNull { it.string("item") == name }
    val look = ArtLookSetting.entries.mapNotNull { setting ->
        item(setting.item)?.toLookValue()?.let { setting to it }
    }
    return ArtSettings(
        look = look.toMap(),
        sleep = item(SLEEP_TIMER)?.toSleepTimer(),
        roomLight = item(ROOM_LIGHT)?.string("value")?.trim()?.lowercase()?.let { value ->
            (value == ON).takeIf { value == ON || value == OFF }
        },
    )
}

private fun JsonObject.toLookValue(): ArtLookValue? {
    val value = string("value")?.trim()?.toIntOrNull()
    val min = string("min")?.trim()?.toIntOrNull()
    val range = string("max")?.trim()?.toIntOrNull()?.let { max -> min?.rangeTo(max) }?.takeIf { it.first < it.last }
    return if (value == null || range == null) null else ArtLookValue(value.coerceIn(range), range)
}

/** Null when the TV names no times to choose from. */
private fun JsonObject.toSleepTimer(): SleepTimer? {
    val options = parseNestedArray(this["valid_values"]).orEmpty().mapNotNull { element ->
        (element as? JsonPrimitive)?.content?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    }
    val minutes = string("value")?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    return if (options.isEmpty()) null else SleepTimer(minutes, options)
}
