package com.mena97villalobos.theframer.tv.protocol

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val NO_MAT = "none"
private const val CHANNELS = 3
private const val BYTE_BITS = 8
private const val FULL = 0xFF

/**
 * One of the TV's own mats: a [type] such as `modern` in a [colour] such as `polar`, by the TV's names. They are lower
 * case here; art API 6.0 is reported to send some in capitals.
 */
internal data class TvMat(val type: String, val colour: String) {
    /** What the TV calls it. */
    val id: String get() = "${type}_$colour"
}

/** The colour [name] of the TV's mats, and what it looks like. */
internal data class TvMatColour(val name: String, val argb: Int)

/** What the TV has to put around a picture. */
internal data class TvMats(val types: List<String>, val colours: List<TvMatColour>)

/** The mats the TV has; null when it has none, or does not say. */
internal suspend fun ArtSession.mats(): TvMats? = try {
    request("get_matte_list")?.let(::parseMats)
} catch (_: FrameTvException.TvError) {
    null
}

/** Puts [mat] around [contentId], or takes away the one it has. Some TVs do so without a word: list again to see. */
internal suspend fun ArtSession.setMat(contentId: String, mat: TvMat?) {
    val fields = mapOf("content_id" to JsonPrimitive(contentId), "matte_id" to JsonPrimitive(mat?.id ?: NO_MAT))
    request("change_matte", fields)
}

/** The names of the TV's photo filters, in its order and spelling, which it wants back; empty when it has none. */
internal suspend fun ArtSession.filters(): List<String> = try {
    request("get_photo_filter_list")?.let(::parseFilters).orEmpty()
} catch (_: FrameTvException.TvError) {
    emptyList()
}

/** What each of [filters] does, as a small picture the TV has for it. Those it has none for are left out. */
internal suspend fun ArtSession.filterPreviews(filters: List<String>): Map<String, ByteArray> {
    if (filters.isEmpty()) return emptyMap()
    val names = buildJsonArray { filters.forEach { add(buildJsonObject { put("filter_id", it) }) } }
    val fields = mapOf<String, JsonElement>(
        "filter_id_list" to names,
        "conn_info" to socketConnInfo(newConnectionId(), newId()),
    )
    val reply = request("get_photo_filter_thumbnail_list", fields, timeouts.listMillis)
        ?: throw FrameTvException.NoReply("get_photo_filter_thumbnail_list")
    val connection = parseConnInfo(reply, host)
        ?: throw FrameTvException.Protocol("get_photo_filter_thumbnail_list has no conn_info")
    if (connection.secured) delay(timeouts.preSocketDelayMillis)
    return receiver.receive(connection, filters.size)
}

/** Puts [filter] on [contentId]; true when the TV answered. It does not tell afterwards which one a picture has. */
internal suspend fun ArtSession.setFilter(contentId: String, filter: String): Boolean {
    val fields = mapOf("content_id" to JsonPrimitive(contentId), "filter_id" to JsonPrimitive(filter))
    return request("set_photo_filter", fields) != null
}

/** The mat with this id; null for `none`, a blank one, and one without a colour. */
internal fun parseMat(matteId: String?): TvMat? {
    val parts = matteId.orEmpty().trim().lowercase().split('_', limit = 2)
    return if (parts.size == 2 && parts.all { it.isNotEmpty() }) TvMat(parts[0], parts[1]) else null
}

/** The mats of a `get_matte_list` reply; null when there is no type or no colour to choose. */
internal fun parseMats(reply: ArtReply): TvMats? {
    val types = objects(reply, "matte_type_list")
        .mapNotNull { it.string("matte_type")?.trim()?.lowercase() }
        .filter { it.isNotEmpty() && it != NO_MAT }
        .distinct()
    val colours = objects(reply, "matte_color_list").mapNotNull(::matColour).distinctBy { it.name }
    return TvMats(types, colours).takeIf { types.isNotEmpty() && colours.isNotEmpty() }
}

private fun matColour(item: JsonObject): TvMatColour? {
    val name = item.string("color")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    val channels = listOf("R", "G", "B").mapNotNull { item.string(it)?.trim()?.toIntOrNull()?.takeIf { it in 0..FULL } }
    if (name == null || channels.size < CHANNELS) return null
    return TvMatColour(name, channels.fold(FULL) { argb, channel -> (argb shl BYTE_BITS) or channel })
}

/** The filters of a `get_photo_filter_list` reply. */
internal fun parseFilters(reply: ArtReply): List<String> =
    objects(reply, "filter_list").mapNotNull { it.string("filter_id")?.takeIf(String::isNotBlank) }.distinct()

private fun objects(reply: ArtReply, list: String): List<JsonObject> =
    parseNestedArray(reply.body[list]).orEmpty().mapNotNull { it as? JsonObject }
