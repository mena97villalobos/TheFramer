package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The two settings of how art looks on the TV, with the names the TV has for them. */
internal enum class ArtLookSetting(val item: String, val setRequest: String) {
    Brightness("brightness", "set_brightness"),
    ColourTone("color_temperature", "set_color_temperature"),
}

/** Where a setting stands, and the values the TV takes for it. */
internal data class ArtLookValue(val value: Int, val range: IntRange)

/**
 * How art looks on the TV, for the settings it has. Empty when the TV has none, or refuses the question as TVs before
 * art API 4 do; null when it does not answer at all.
 */
internal suspend fun ArtSession.artLook(): Map<ArtLookSetting, ArtLookValue>? = try {
    request("get_artmode_settings")?.let(::parseArtLook)
} catch (_: FrameTvException.TvError) {
    emptyMap()
}

/** Sets [setting] to [value]. The TV may do so without a word, so read [artLook] again to see what it did. */
internal suspend fun ArtSession.setArtLook(setting: ArtLookSetting, value: Int) {
    request(setting.setRequest, mapOf("value" to JsonPrimitive(value)))
}

/** The settings of a `get_artmode_settings` reply: a list in a string, with every number a string too. */
internal fun parseArtLook(reply: ArtReply): Map<ArtLookSetting, ArtLookValue> {
    val items = parseNestedArray(reply.body["data"]).orEmpty().mapNotNull { it as? JsonObject }
    return ArtLookSetting.entries.mapNotNull { setting ->
        items.firstOrNull { it.string("item") == setting.item }?.toLookValue()?.let { setting to it }
    }.toMap()
}

private fun JsonObject.toLookValue(): ArtLookValue? {
    val value = string("value")?.trim()?.toIntOrNull()
    val min = string("min")?.trim()?.toIntOrNull()
    val range = string("max")?.trim()?.toIntOrNull()?.let { max -> min?.rangeTo(max) }?.takeIf { it.first < it.last }
    return if (value == null || range == null) null else ArtLookValue(value.coerceIn(range), range)
}
