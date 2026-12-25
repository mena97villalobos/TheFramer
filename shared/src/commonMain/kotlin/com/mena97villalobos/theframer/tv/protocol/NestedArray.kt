package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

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
 * A JSON array the TV sends inside a string (`content_list`, `slideshow_interval`), or null when there is none or it
 * cannot be read. An empty string is an empty list; art API 6.0 is reported to send some of these with HTML entities
 * (`&#34;` for a quote), which are decoded and tried again.
 */
internal fun parseNestedArray(value: JsonElement?): List<JsonElement>? =
    value as? JsonArray ?: (value as? JsonPrimitive)?.takeIf { it.isString }?.let { parseArrayText(it.content.trim()) }

private fun parseArrayText(text: String): List<JsonElement>? {
    // The parser takes `&#34;3&#34;` in an array as a bare value, so an encoded list is decoded before parsing.
    val decoded = if ('"' !in text && '&' in text) decodeHtmlEntities(text) else text
    return if (text.isEmpty()) emptyList() else parseArrayOrNull(decoded) ?: parseArrayOrNull(decodeHtmlEntities(text))
}

private fun parseArrayOrNull(text: String): List<JsonElement>? =
    runCatching { libraryJson.parseToJsonElement(text) as? JsonArray }.getOrNull()

private fun decodeHtmlEntities(text: String): String =
    HTML_ENTITIES.fold(text) { decoded, (entity, character) -> decoded.replace(entity, character) }
