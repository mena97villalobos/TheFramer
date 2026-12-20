package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Smithsonian Open Access (`/search` on api.si.edu), paintings from two art units that publish them as CC0: SAAM
 * (American Art Museum) and HMSG (Hirshhorn). The Portrait Gallery is left out: nearly all of it is portraits. Only
 * media whose `usage.access` is CC0 are kept. [apiKey] is an api.data.gov key.
 *
 * Checked against the live API on 2026-12-19 (with the public DEMO_KEY): the Solr query
 * `object_type:"Paintings" AND online_media_type:Images AND unit_code:(...)` returns painting records, and the
 * `ids.si.edu` delivery URL honours `&max=N` (it never upscales past the scan's own size, about 3000 px for SAAM).
 * The search term is reduced to letters and digits and ANDed word by word, so it cannot change the query's shape.
 * At most [maxConcurrent] requests are in flight.
 */
class SmithsonianClient(
    private val http: HttpClient,
    private val apiKey: String,
    private val baseUrl: String = BASE_URL,
    maxConcurrent: Int = MAX_CONCURRENT,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Smithsonian

    private val permits = Semaphore(maxConcurrent)

    override suspend fun featured(): GalleryResult<List<Artwork>> =
        fetch("landscape AND unit_code:SAAM AND $RESTRICTIONS")

    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val words = sanitizeSmithsonianTerm(query)
        if (words.isEmpty()) return GalleryResult.Success(emptyList())
        return fetch("(${words.joinToString(" AND ")}) AND unit_code:($UNITS) AND $RESTRICTIONS")
    }

    fun close() = http.close()

    private suspend fun fetch(q: String): GalleryResult<List<Artwork>> = permits.withPermit {
        guardedGallery {
            val response = http.get("$baseUrl/search") {
                parameter("q", q)
                parameter("rows", GALLERY_SEARCH_LIMIT)
                parameter("start", 0)
                parameter("api_key", apiKey)
            }
            response.requireGallerySuccess()
            response.body<SiSearchDto>().response.rows.mapNotNull { it.toArtworkOrNull() }
        }
    }

    companion object {
        const val BASE_URL = "https://api.si.edu/openaccess/api/v1.0"
        const val MAX_CONCURRENT = 4
        const val UNITS = "SAAM OR HMSG"
        const val RESTRICTIONS = "online_media_type:Images AND object_type:\"Paintings\""
    }
}

/** The letters and digits of each word in [query], without AND/OR/NOT; nothing else reaches the Solr query. */
internal fun sanitizeSmithsonianTerm(query: String): List<String> = query
    .map { if (it.isLetterOrDigit()) it else ' ' }
    .joinToString("")
    .split(' ')
    .filter { it.isNotEmpty() && it.uppercase() !in setOf("AND", "OR", "NOT") }

@Serializable
internal data class SiSearchDto(val response: SiResponseDto = SiResponseDto())

@Serializable
internal data class SiResponseDto(val rows: List<SiRowDto> = emptyList())

@Serializable
internal data class SiRowDto(
    val id: String = "",
    val title: String = "",
    val content: SiContentDto = SiContentDto(),
)

@Serializable
internal data class SiContentDto(
    val freetext: SiFreetextDto = SiFreetextDto(),
    val descriptiveNonRepeating: SiDescriptiveDto = SiDescriptiveDto(),
)

@Serializable
internal data class SiFreetextDto(
    val date: List<SiLabelDto> = emptyList(),
    val name: List<SiLabelDto> = emptyList(),
    val physicalDescription: List<SiLabelDto> = emptyList(),
)

@Serializable
internal data class SiLabelDto(val label: String = "", val content: String = "")

@Serializable
internal data class SiDescriptiveDto(
    val guid: String = "",
    @SerialName("record_ID") val recordId: String = "",
    @SerialName("record_link") val recordLink: String = "",
    @SerialName("online_media") val onlineMedia: SiOnlineMediaDto = SiOnlineMediaDto(),
)

@Serializable
internal data class SiOnlineMediaDto(val media: List<SiMediaDto> = emptyList())

@Serializable
internal data class SiMediaDto(
    val type: String = "",
    val idsId: String = "",
    val content: String = "",
    val thumbnail: String = "",
    val usage: SiUsageDto = SiUsageDto(),
    val resources: List<SiResourceDto> = emptyList(),
)

@Serializable
internal data class SiUsageDto(val access: String = "")

@Serializable
internal data class SiResourceDto(val label: String = "", val url: String = "")

private const val FULL_SIZE = 3840
private const val THUMB_SIZE = 600

// "Thomas Moran, born Bolton, England 1837-died ..." and "Paul Signac, French, 1863 - 1935": the name alone.
private val lifeDates = Regex("""(?i:,?\s+(born|died|active)\b.*)|,\s+([A-Z][a-z]+,|\d).*""")

private fun SiMediaDto.isFreeImage(): Boolean =
    type.equals("Images", ignoreCase = true) && usage.access.equals("CC0", ignoreCase = true)

private fun SiMediaDto.deliveryUrl(): String? = content.takeIf { it.isNotBlank() }
    ?: idsId.takeIf { it.isNotBlank() }?.let { "https://ids.si.edu/ids/deliveryService?id=$it" }

private fun String.withMax(size: Int): String = if ("deliveryService" in this) "$this&max=$size" else this

private fun SiMediaDto.fullImageUrl(): String? = deliveryUrl()?.withMax(FULL_SIZE)
    ?: resources.firstOrNull { it.label == "High-resolution JPEG" }?.url?.takeIf { it.isNotBlank() }

/** The artwork the row describes, or null when it has no CC0 image. */
internal fun SiRowDto.toArtworkOrNull(): Artwork? {
    val info = content.descriptiveNonRepeating
    val media = info.onlineMedia.media.firstOrNull { it.isFreeImage() && it.fullImageUrl() != null }
    val full = media?.fullImageUrl() ?: return null
    val details = content.freetext.physicalDescription
    val thumbnail = media.thumbnail.takeIf { it.isNotBlank() }?.withMax(THUMB_SIZE) ?: full
    return Artwork(
        source = ArtSource.Smithsonian,
        id = info.recordId.ifBlank { id },
        title = title.ifBlank { "Untitled" },
        artist = content.freetext.name.firstOrNull { it.content.isNotBlank() }
            ?.content?.replace(lifeDates, "")?.trim()
            ?: "Unknown artist",
        date = content.freetext.date.firstOrNull { it.content.isNotBlank() }?.content.orEmpty(),
        medium = details.firstOrNull { it.label.equals("Medium", ignoreCase = true) }?.content.orEmpty(),
        dimensions = details.firstOrNull { it.label.equals("Dimensions", ignoreCase = true) }?.content.orEmpty(),
        imageUrl = full,
        thumbnailUrl = thumbnail,
        objectUrl = info.recordLink.ifBlank { info.guid },
    )
}
