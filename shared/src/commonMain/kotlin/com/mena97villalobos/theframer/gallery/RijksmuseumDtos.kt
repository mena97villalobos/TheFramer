package com.mena97villalobos.theframer.gallery

import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel"
private const val TECHNIQUE = "http://www.europeanafashion.eu/edmfp/technique"
private const val ENGLISH = "en"
private const val IIIF_FULL_IMAGE_SUFFIX = "/full/max/0/default.jpg"
private const val OBJECT_PAGE_URL = "https://www.rijksmuseum.nl/en/collection/"
private const val RESOLVER_URL = "https://id.rijksmuseum.nl/"

/** The long side the Frame needs; `!w,h` fits inside the box and never upscales a smaller source. */
private const val IMAGE_SIZE = "!3840,3840"

// As wide as the box, but for very tall works; a confined size, so a narrow source is not refused.
private const val THUMBNAIL_SIZE = "!$THUMBNAIL_WIDTH,${2 * THUMBNAIL_WIDTH}"
private const val PREVIEW_SIZE = "!$PREVIEW_WIDTH,${2 * PREVIEW_WIDTH}"

private val PUBLIC_DOMAIN_RIGHTS = listOf(
    "creativecommons.org/publicdomain/mark/",
    "creativecommons.org/publicdomain/zero/",
)

private val WHITESPACE = Regex("\\s+")

/** A Linked Art Search page; `orderedItems[].id` are identifiers like `https://id.rijksmuseum.nl/200108369`. */
@Serializable
internal data class RijksSearchDto(val orderedItems: List<RijksSearchItemDto> = emptyList())

@Serializable
internal data class RijksSearchItemDto(val id: String = "")

/**
 * An object in the `edm-framed` profile (Europeana Data Model, JSON-LD). The varying fields stay [JsonElement]: the
 * same field arrives as a string, a `{"@language","@value"}` object, an array of those, a language map, or a concept
 * node carrying a `skos:prefLabel`, and a strict type would silently drop the painting.
 */
@Serializable
internal data class RijksRecordDto(
    @SerialName("aggregatedCHO") val cho: RijksObjectDto = RijksObjectDto(),
    val edmRights: JsonElement? = null,
    val isShownBy: JsonElement? = null,
    val isShownAt: JsonElement? = null,
)

@Serializable
internal data class RijksObjectDto(
    val title: JsonElement? = null,
    val created: JsonElement? = null,
    val creator: JsonElement? = null,
    val medium: JsonElement? = null,
    @SerialName(TECHNIQUE) val technique: JsonElement? = null,
    val extent: JsonElement? = null,
    val identifier: JsonElement? = null,
)

/**
 * The artwork the record describes, with [id] (the numeric part of its persistent identifier) as [Artwork.id]; null
 * when it has no image or its rights are not the Public Domain Mark or CC0.
 */
internal fun RijksRecordDto.toArtworkOrNull(id: String, source: ArtSource): Artwork? {
    val image = isShownBy.uri()
    if (image.isBlank() || !edmRights.uri().isPublicDomainRights()) return null
    val iiifBase = image.removeSuffix(IIIF_FULL_IMAGE_SUFFIX).takeIf { image.endsWith(IIIF_FULL_IMAGE_SUFFIX) }
    val objectNumber = cho.identifier.texts().firstOrNull()?.value.orEmpty()
    // A painting's technique is "painting", and a print's material is "paper": the other one says more.
    val materials = cho.medium.labels()
    val techniques = cho.technique.labels()
    val sized: (String) -> String = { size -> iiifBase?.let { "$it/full/$size/0/default.jpg" } ?: image }
    return Artwork(
        source = source,
        id = id,
        title = cho.title.preferredText().ifBlank { "Untitled" },
        artist = cho.creator.labels().ifBlank { "Unknown artist" },
        date = cho.created.preferredText(),
        medium = if (source.kind == GalleryKind.Paintings) materials else techniques.ifBlank { materials },
        dimensions = cho.extent.preferredText(),
        imageUrl = sized(IMAGE_SIZE),
        thumbnailUrl = sized(THUMBNAIL_SIZE),
        previewUrl = sized(PREVIEW_SIZE),
        objectUrl = when {
            objectNumber.isNotBlank() -> OBJECT_PAGE_URL + objectNumber.encodeURLPathPart()
            else -> isShownAt.uri().ifBlank { RESOLVER_URL + id }
        },
    )
}

private data class RijksText(val language: String?, val value: String)

private fun String.isPublicDomainRights(): Boolean {
    val bare = substringAfter("://")
    return PUBLIC_DOMAIN_RIGHTS.any { bare.startsWith(it) }
}

/** The English text if there is one, else an untagged one, else the first in any language. */
private fun List<RijksText>.preferred(): String {
    val chosen = firstOrNull { it.language?.startsWith(ENGLISH) == true }
        ?: firstOrNull { it.language == null }
        ?: firstOrNull()
    return chosen?.value.orEmpty()
}

private fun JsonElement?.preferredText(): String = texts().preferred()

/** One preferred label per node (creators, materials), joined. */
private fun JsonElement?.labels(): String {
    val nodes = (this as? JsonArray)?.toList() ?: listOfNotNull(this)
    return nodes.map { it.preferredText() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
}

private fun JsonElement?.texts(): List<RijksText> = when (this) {
    null -> emptyList()
    is JsonArray -> flatMap { it.texts() }
    is JsonPrimitive -> listOfNotNull(stringOrNull()?.let { RijksText(null, it) })
    is JsonObject -> objectTexts()
}

private fun JsonObject.objectTexts(): List<RijksText> = when {
    "@value" in this -> listOfNotNull(taggedText())

    PREF_LABEL in this -> get(PREF_LABEL).texts()

    "id" in this || "type" in this || "@id" in this -> emptyList()

    else -> entries.flatMap { (language, values) ->
        values.texts().map { RijksText(language, it.value) }
    }
}

private fun JsonObject.taggedText(): RijksText? =
    get("@value").stringOrNull()?.let { RijksText(get("@language").stringOrNull(), it) }

private fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)
    ?.takeIf { it.isString }
    ?.content
    ?.replace(WHITESPACE, " ")
    ?.trim()
    ?.ifEmpty { null }

/** A link written as a string, as `{"id": ...}` or `{"@id": ...}`, or the first of an array of those. */
private fun JsonElement?.uri(): String = when (this) {
    is JsonPrimitive -> stringOrNull()
    is JsonObject -> (get("id") ?: get("@id")).stringOrNull()
    is JsonArray -> firstOrNull().uri()
    null -> null
}.orEmpty()
