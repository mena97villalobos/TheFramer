package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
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
 */
class SmithsonianClient(private val http: HttpClient, private val apiKey: String) :
    PagedCollection(ArtSource.Smithsonian) {
    override suspend fun load(query: String, batch: Int): ArtPage {
        val words = sanitizeSmithsonianTerm(query)
        if (words.isEmpty() && query.isNotEmpty()) return ArtPage(emptyList(), hasMore = false)
        val works = if (words.isEmpty()) FEATURED else "(${words.joinToString(" AND ")}) AND unit_code:($UNITS)"
        val answer = http.getJson<SiSearchDto>("$API/search") {
            parameter("q", "$works AND $RESTRICTIONS")
            parameter("rows", PAGE_SIZE)
            parameter("start", batch * PAGE_SIZE)
            parameter("api_key", apiKey)
        }.response
        return ArtPage(answer.rows.mapNotNull { it.toArtworkOrNull() }, (batch + 1) * PAGE_SIZE < answer.rowCount)
    }

    private companion object {
        const val API = "https://api.si.edu/openaccess/api/v1.0"
        const val UNITS = "SAAM OR HMSG"
        const val FEATURED = "landscape AND unit_code:SAAM"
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
internal data class SiResponseDto(
    @Serializable(with = ReadableRecords::class) val rows: List<SiRowDto> = emptyList(),
    val rowCount: Int = 0,
)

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
internal data class SiResourceDto(
    val label: String = "",
    val url: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

private const val HIGH_RESOLUTION = "High-resolution JPEG"

// "Thomas Moran, born Bolton, England 1837-died ..." and "Paul Signac, French, 1863 - 1935": the name alone.
private val lifeDates = Regex("""(?i:,?\s+(born|died|active)\b.*)|,\s+([A-Z][a-z]+,|\d).*""")

private fun SiMediaDto.isFreeImage(): Boolean =
    type.equals("Images", ignoreCase = true) && usage.access.equals("CC0", ignoreCase = true)

private fun SiMediaDto.deliveryUrl(): String? = content.takeIf { it.isNotBlank() }
    ?: idsId.takeIf { it.isNotBlank() }?.let { "https://ids.si.edu/ids/deliveryService?id=$it" }

private fun String.withMax(size: Int): String = if ("deliveryService" in this) "$this&max=$size" else this

private fun SiMediaDto.highResolution(): SiResourceDto? = resources.firstOrNull { it.label == HIGH_RESOLUTION }

private fun SiMediaDto.fullImageUrl(): String? =
    deliveryUrl()?.withMax(PANEL_LONG_SIDE) ?: highResolution()?.url?.takeIf { it.isNotBlank() }

/** The artwork the row describes, or null when it has no CC0 image. */
internal fun SiRowDto.toArtworkOrNull(): Artwork? {
    val info = content.descriptiveNonRepeating
    val media = info.onlineMedia.media.firstOrNull { it.isFreeImage() && it.fullImageUrl() != null }
    val full = media?.fullImageUrl() ?: return null
    val details = content.freetext.physicalDescription
    val smaller = media.thumbnail.takeIf { it.isNotBlank() }
    // The delivery service never sends more than this JPEG has, whatever size it is asked for.
    val size = media.highResolution()?.let { PixelSize(it.width, it.height) } ?: PixelSize()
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
        thumbnailUrl = smaller?.withMax(THUMBNAIL_WIDTH) ?: full,
        objectUrl = info.recordLink.ifBlank { info.guid },
        previewUrl = smaller?.withMax(PREVIEW_WIDTH) ?: full,
        width = size.width,
        height = size.height,
    )
}
