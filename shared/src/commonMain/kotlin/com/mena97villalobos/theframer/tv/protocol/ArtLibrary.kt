package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The art-mode folders a content id belongs to. A favourite is listed a second time under [FAVOURITES]. */
internal object ArtCategory {
    /** Pictures uploaded from phones and this app. */
    const val MY_PHOTOS = "MY-C0002"

    /** The TV's Favourites: My Photos and Art Store pictures marked with the heart. */
    const val FAVOURITES = "MY-C0004"
}

/** One entry of `get_content_list`. */
internal data class TvArtItem(
    val contentId: String,
    val categoryId: String,
    val width: Int?,
    val height: Int?,
    val imageDate: String?,
)

/** What `get_slideshow_status` reports: [minutes] is null while the slideshow is off. */
internal data class SlideshowStatus(
    val minutes: Int?,
    val categoryId: String?,
    val shuffle: Boolean,
    val currentContentId: String?,
)

/** The header in front of each file the TV sends over a D2D socket (thumbnails). */
internal data class D2dFileHeader(
    val fileId: String,
    val fileType: String,
    val length: Long,
    val num: Int,
    val total: Int,
)

private const val SLIDESHOW_OFF = "off"
private const val SHUFFLE_TYPE = "shuffleslideshow"
private const val ORDERED_TYPE = "slideshow"
private const val FIRST_SLIDESHOW_API_MAJOR = 4

private val libraryJson = Json { ignoreUnknownKeys = true }

private val HTML_ENTITIES = listOf(
    "&#34;" to "\"",
    "&quot;" to "\"",
    "&#39;" to "'",
    "&apos;" to "'",
    "&lt;" to "<",
    "&gt;" to ">",
    "&amp;" to "&",
)

/**
 * A JSON array the TV sends inside a string (`content_list`, `slideshow_interval`). An empty string is an empty list;
 * art API 6.0 is reported to send some of these with HTML entities (`&#34;` for a quote), which are decoded and tried
 * again.
 */
internal fun parseNestedArray(value: JsonElement?): List<JsonElement> {
    if (value is JsonArray) return value
    val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
    // The parser takes `&#34;3&#34;` in an array as a bare value, so an encoded list is decoded before parsing.
    val decoded = if ('"' !in text && '&' in text) decodeHtmlEntities(text) else text
    return if (text.isEmpty()) {
        emptyList()
    } else {
        parseArrayOrNull(decoded) ?: parseArrayOrNull(decodeHtmlEntities(text)).orEmpty()
    }
}

private fun parseArrayOrNull(text: String): List<JsonElement>? =
    runCatching { libraryJson.parseToJsonElement(text) as? JsonArray }.getOrNull()

private fun decodeHtmlEntities(text: String): String =
    HTML_ENTITIES.fold(text) { decoded, (entity, character) -> decoded.replace(entity, character) }

/** The items of a `get_content_list` reply. Entries without a content id are dropped. */
internal fun parseContentList(reply: ArtReply): List<TvArtItem> =
    parseNestedArray(reply.body["content_list"]).mapNotNull { element ->
        val item = element as? JsonObject
        val contentId = item?.string("content_id")?.takeIf { it.isNotBlank() }
        if (item == null || contentId == null) {
            null
        } else {
            TvArtItem(
                contentId = contentId,
                categoryId = item.string("category_id").orEmpty(),
                width = item.string("width")?.toIntOrNull(),
                height = item.string("height")?.toIntOrNull(),
                imageDate = item.string("image_date")?.takeIf { it.isNotBlank() },
            )
        }
    }

/** A `get_slideshow_status` (or `get_auto_rotation_status`) reply. */
internal fun parseSlideshowStatus(reply: ArtReply): SlideshowStatus {
    val value = reply.string("value")?.trim()
    return SlideshowStatus(
        minutes = value?.takeUnless { it.equals(SLIDESHOW_OFF, ignoreCase = true) }?.toIntOrNull()?.takeIf { it > 0 },
        categoryId = reply.string("category_id")?.takeIf { it.isNotBlank() },
        shuffle = reply.string("type") == SHUFFLE_TYPE,
        currentContentId = reply.string("current_content_id")?.takeIf { it.isNotBlank() },
    )
}

/** The minutes a `get_available_slideshow_intervals` reply offers, in the TV's order. */
internal fun parseSlideshowIntervals(reply: ArtReply): List<Int> =
    parseNestedArray(reply.body["slideshow_interval"]).mapNotNull { element ->
        (element as? JsonPrimitive)?.content?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    }

/** The header JSON of one D2D file, or null when it lacks a field the transfer needs. */
internal fun parseD2dFileHeader(text: String): D2dFileHeader? {
    val header = parseObjectOrNull(text)
    val fileId = header?.string("fileID")
    val numbers = HEADER_NUMBERS.map { header?.string(it)?.toLongOrNull() }
    return if (fileId == null || null in numbers) {
        null
    } else {
        val (length, num, total) = numbers.filterNotNull()
        D2dFileHeader(fileId, header?.string("fileType").orEmpty(), length, num.toInt(), total.toInt())
    }
}

/** The header fields that must be whole numbers: the file's length, its index and the count. */
private val HEADER_NUMBERS = listOf("fileLength", "num", "total")

/**
 * The request names for the slideshow. Art API 2.03 (2021) calls it `auto_rotation`, 4.3.4.0 and later `slideshow`;
 * each TV ignores or refuses the other name. The first entry is the one [apiVersion] should answer.
 */
internal fun slideshowNames(apiVersion: String?): List<String> {
    val major = apiVersion?.substringBefore('.')?.trim()?.toIntOrNull()
    return if (major != null && major < FIRST_SLIDESHOW_API_MAJOR) {
        listOf("auto_rotation", "slideshow")
    } else {
        listOf("slideshow", "auto_rotation")
    }
}

/** The fields of `set_<name>_status`: minutes or `off`, the folder, and shuffled or in order. */
internal fun slideshowFields(minutes: Int?, categoryId: String, shuffle: Boolean): Map<String, JsonElement> = mapOf(
    "value" to JsonPrimitive(minutes?.takeIf { it > 0 }?.toString() ?: SLIDESHOW_OFF),
    "category_id" to JsonPrimitive(categoryId),
    "type" to JsonPrimitive(if (shuffle) SHUFFLE_TYPE else ORDERED_TYPE),
)

/** `content_id_list` as the TV wants it: `[{"content_id": ...}, ...]`. */
internal fun contentIdList(contentIds: List<String>): JsonArray = buildJsonArray {
    contentIds.forEach { id -> add(buildJsonObject { put("content_id", id) }) }
}

/** The `conn_info` a thumbnail request carries: a socket transfer with its own [connectionId] and [id]. */
internal fun socketConnInfo(connectionId: Long, id: String): JsonObject = buildJsonObject {
    put("d2d_mode", "socket")
    put("connection_id", connectionId)
    put("id", id)
}
