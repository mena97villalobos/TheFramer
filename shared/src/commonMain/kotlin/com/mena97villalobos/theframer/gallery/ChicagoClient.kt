package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.min

/** Which works of the Art Institute of Chicago a [ChicagoClient] reads, and which of them it shows first. */
class ChicagoScope private constructor(
    val source: ArtSource,
    /** The museum's artwork types. */
    val types: List<Int>,
    /** The search that stands for the featured set; the museum's best-known works ("boosted") when it is null. */
    val featuredSearch: String?,
) {
    companion object {
        private const val PAINTING = 1
        private const val PHOTOGRAPH = 2

        val Paintings = ChicagoScope(ArtSource.Chicago, listOf(PAINTING), featuredSearch = null)

        /** Only five photographs are boosted, so the featured set is a search. */
        val Photographs = ChicagoScope(ArtSource.ChicagoPhotographs, listOf(PHOTOGRAPH), featuredSearch = "landscape")
    }
}

/**
 * The Art Institute of Chicago's public API (no key). Every request is filtered to public-domain works of the
 * [scope]'s types, whose images are CC0. The search reads titles, artists, subjects and the museum's descriptions of
 * the pictures, and every word has to be found: the API's plain `q` parameter only ranks beside a filter, so it
 * answers any word at all with the whole collection. Images come from its IIIF server, which sends 3000 px at most
 * (3840 is refused).
 */
class ChicagoClient(private val http: HttpClient, private val scope: ChicagoScope = ChicagoScope.Paintings) :
    PagedCollection(scope.source) {
    override suspend fun load(query: String, batch: Int): ArtPage {
        val words = query.ifEmpty { scope.featuredSearch }
        val size = if (words == null) MAX_BATCH else PAGE_SIZE
        val answer = http.getJson<ChicagoPageDto>("$API/artworks/search") {
            freeWorksOf(scope)
            if (words == null) parameter("query[bool][filter][2][term][is_boosted]", true) else matching(words)
            parameter("fields", FIELDS)
            parameter("limit", size)
            parameter("page", batch + 1)
        }
        val works = answer.data.mapNotNull { it.toArtworkOrNull(scope.source) }.wideFirst()
        // The API refuses to go past its first 1,000 results.
        val hasMore = batch + 1 < answer.pagination.totalPages && (batch + 2) * size <= MAX_RESULTS
        return ArtPage(works, hasMore)
    }

    private companion object {
        const val API = "https://api.artic.edu/api/v1"
        const val MAX_BATCH = 100
        const val MAX_RESULTS = 1000
        const val FIELDS =
            "id,title,artist_title,artist_display,date_display,medium_display,dimensions,image_id,is_public_domain," +
                "thumbnail"
    }
}

private fun HttpRequestBuilder.freeWorksOf(scope: ChicagoScope) {
    parameter("query[bool][filter][0][term][is_public_domain]", true)
    scope.types.forEachIndexed { index, type ->
        parameter("query[bool][filter][1][terms][artwork_type_id][$index]", type)
    }
}

private val SEARCHED_FIELDS = listOf("title", "artist_title", "subject_titles", "term_titles", "thumbnail.alt_text")

private fun HttpRequestBuilder.matching(words: String) {
    val match = "query[bool][must][0][multi_match]"
    parameter("$match[query]", words)
    parameter("$match[type]", "cross_fields")
    parameter("$match[operator]", "and")
    SEARCHED_FIELDS.forEachIndexed { index, field -> parameter("$match[fields][$index]", field) }
}

private const val IIIF = "https://www.artic.edu/iiif/2"
private const val PAGES = "https://www.artic.edu/artworks"

/** The IIIF server's largest size, on the long side. */
private const val MAX_IMAGE_SIZE = 3000

/** The artwork the record describes, or null when its image is missing or not free to use. */
internal fun ChicagoArtworkDto.toArtworkOrNull(source: ArtSource): Artwork? {
    if (!isPublicDomain || imageId.isNullOrBlank()) return null
    // Of the scan, although the field is called thumbnail.
    val scan = PixelSize(thumbnail?.width ?: 0, thumbnail?.height ?: 0)
    val size = scan.fittedInto(MAX_IMAGE_SIZE)
    val image = "$IIIF/$imageId/full"
    return Artwork(
        source = source,
        id = id.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artistTitle?.takeIf { it.isNotBlank() }
            ?: artistDisplay?.lineSequence()?.firstOrNull()?.substringBefore(" (")?.takeIf { it.isNotBlank() }
            ?: "Unknown artist",
        date = dateDisplay.orEmpty(),
        medium = mediumDisplay.orEmpty(),
        dimensions = dimensions.orEmpty(),
        imageUrl = "$image/!$MAX_IMAGE_SIZE,$MAX_IMAGE_SIZE/0/default.jpg",
        thumbnailUrl = "$image/${size.widthUpTo(THUMBNAIL_WIDTH)},/0/default.jpg",
        objectUrl = "$PAGES/$id",
        previewUrl = "$image/${size.widthUpTo(PREVIEW_WIDTH)},/0/default.jpg",
        width = size.width,
        height = size.height,
    )
}

/** [wanted], or this width when it is smaller: a IIIF server refuses to enlarge. */
internal fun PixelSize.widthUpTo(wanted: Int): Int = if (width > 0) min(width, wanted) else wanted

@Serializable
internal data class ChicagoPageDto(
    val pagination: ChicagoPaginationDto = ChicagoPaginationDto(),
    @Serializable(with = ReadableRecords::class) val data: List<ChicagoArtworkDto> = emptyList(),
)

@Serializable
internal data class ChicagoPaginationDto(@SerialName("total_pages") val totalPages: Int = 0)

@Serializable
internal data class ChicagoArtworkDto(
    val id: Long = 0,
    val title: String = "",
    @SerialName("artist_title") val artistTitle: String? = null,
    @SerialName("artist_display") val artistDisplay: String? = null,
    @SerialName("date_display") val dateDisplay: String? = null,
    @SerialName("medium_display") val mediumDisplay: String? = null,
    val dimensions: String? = null,
    @SerialName("image_id") val imageId: String? = null,
    @SerialName("is_public_domain") val isPublicDomain: Boolean = false,
    val thumbnail: ChicagoThumbnailDto? = null,
)

@Serializable
internal data class ChicagoThumbnailDto(val width: Int? = null, val height: Int? = null)
