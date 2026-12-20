package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * SMK, the National Gallery of Denmark: open API (`/art/search/`, no key), public-domain paintings with an image.
 *
 * Written from the API documentation and public examples, not tried against the live API on 2026-12-19: api.smk.dk
 * did not answer from the development network that day. Field names and the IIIF URL shape are therefore unverified
 * here; technique, material and dimension values are read leniently (string or object), and the client falls back to
 * `image_native` when `image_iiif_id` is not a URL.
 *
 * Results are filtered by `has_image`, `public_domain` and `object_names:maleri` (painting). Full images use the
 * IIIF size request `!3840,3840` (fit within 3840 px on the long side, never upscaled). At most [maxConcurrent]
 * requests are in flight.
 */
class SmkClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
    maxConcurrent: Int = MAX_CONCURRENT,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Smk

    private val permits = Semaphore(maxConcurrent)

    override suspend fun featured(): GalleryResult<List<Artwork>> = fetch(FEATURED_TERM)

    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = sanitizeSmkTerm(query)
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        return fetch(term)
    }

    fun close() = http.close()

    private suspend fun fetch(term: String): GalleryResult<List<Artwork>> = permits.withPermit {
        guardedGallery {
            val response = http.get("$baseUrl/art/search/") {
                parameter("keys", term)
                parameter("filters", FILTERS)
                parameter("offset", 0)
                parameter("rows", GALLERY_SEARCH_LIMIT)
                parameter("lang", "en")
            }
            response.requireGallerySuccess()
            response.body<SmkSearchDto>().items.mapNotNull { it.toArtworkOrNull() }
        }
    }

    companion object {
        const val BASE_URL = "https://api.smk.dk/api/v1"
        const val MAX_CONCURRENT = 4
        const val FILTERS = "[has_image:true],[public_domain:true],[object_names:maleri]"
        const val FEATURED_TERM = "landskab"
    }
}

/** Keeps letters, digits and spaces only, and drops the AND/OR/NOT words, so a term cannot act as query syntax. */
internal fun sanitizeSmkTerm(query: String): String = query
    .map { if (it.isLetterOrDigit()) it else ' ' }
    .joinToString("")
    .split(' ')
    .filter { it.isNotEmpty() && it.uppercase() !in OPERATORS }
    .joinToString(" ")

private val OPERATORS = setOf("AND", "OR", "NOT")

@Serializable
internal data class SmkSearchDto(val items: List<SmkItemDto> = emptyList())

@Serializable
internal data class SmkItemDto(
    @SerialName("object_number") val objectNumber: String = "",
    val titles: List<SmkTitleDto> = emptyList(),
    val production: List<SmkProductionDto> = emptyList(),
    @SerialName("production_date") val productionDate: List<SmkDateDto> = emptyList(),
    @SerialName("image_thumbnail") val imageThumbnail: String = "",
    @SerialName("image_native") val imageNative: String = "",
    @SerialName("image_iiif_id") val imageIiifId: String = "",
    @SerialName("has_image") val hasImage: Boolean = true,
    @SerialName("public_domain") val publicDomain: Boolean = false,
    @SerialName("frontend_url") val frontendUrl: String = "",
    val techniques: List<JsonElement> = emptyList(),
    val materials: List<JsonElement> = emptyList(),
    val dimensions: List<SmkDimensionDto> = emptyList(),
)

@Serializable
internal data class SmkTitleDto(val title: String = "")

@Serializable
internal data class SmkProductionDto(
    val creator: String = "",
    @SerialName("creator_forename") val creatorForename: String = "",
    @SerialName("creator_surname") val creatorSurname: String = "",
)

@Serializable
internal data class SmkDateDto(val period: String = "")

@Serializable
internal data class SmkDimensionDto(
    val type: String = "",
    val value: JsonElement? = null,
    val unit: String = "",
)

private const val IIIF_FULL_SIZE = "!3840,3840"
private const val IIIF_THUMB_SIZE = "!400,400"

private fun String.iiif(size: String): String = "${trimEnd('/')}/full/$size/0/default.jpg"

private fun JsonElement.text(): String? = when (this) {
    is JsonPrimitive -> contentOrNull
    is JsonObject -> (this["name"] as? JsonPrimitive)?.contentOrNull
    else -> null
}

private fun SmkProductionDto.artistName(): String = creator.ifBlank {
    listOf(creatorForename, creatorSurname).filter { it.isNotBlank() }.joinToString(" ")
}

private fun SmkDimensionDto.describe(): String? {
    val number = (value as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    return "$type $number $unit".trim()
}

private fun SmkItemDto.isFree(): Boolean = publicDomain && hasImage && objectNumber.isNotBlank()

/** The artwork the DTO describes, or null when it is not public domain or has no image. */
internal fun SmkItemDto.toArtworkOrNull(): Artwork? {
    val iiif = imageIiifId.takeIf { it.startsWith("http") }
    val full = iiif?.iiif(IIIF_FULL_SIZE) ?: imageNative.takeIf { it.isNotBlank() }
    if (!isFree() || full == null) return null
    val thumbnail = imageThumbnail.ifBlank { iiif?.iiif(IIIF_THUMB_SIZE).orEmpty() }.ifBlank { full }
    return Artwork(
        source = ArtSource.Smk,
        id = objectNumber,
        title = titles.firstOrNull { it.title.isNotBlank() }?.title ?: "Untitled",
        artist = production.map { it.artistName() }.firstOrNull { it.isNotBlank() } ?: "Unknown artist",
        date = productionDate.firstOrNull { it.period.isNotBlank() }?.period.orEmpty(),
        medium = (techniques + materials).mapNotNull { it.text() }.filter { it.isNotBlank() }.distinct()
            .joinToString(", "),
        dimensions = dimensions.mapNotNull { it.describe() }.joinToString(", "),
        imageUrl = full,
        thumbnailUrl = thumbnail,
        objectUrl = frontendUrl.ifBlank { "https://open.smk.dk/artwork/image/$objectNumber" },
    )
}
