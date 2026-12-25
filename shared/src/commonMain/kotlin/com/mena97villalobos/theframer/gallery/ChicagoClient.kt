package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which works of the Art Institute of Chicago a [ChicagoClient] reads, and which of them it shows first. */
class ChicagoScope private constructor(
    val source: ArtSource,
    /** The museum's artwork types. */
    val types: List<Int>,
    val featured: ChicagoFeatured,
) {
    companion object {
        private const val PAINTING = 1
        private const val PHOTOGRAPH = 2
        private const val DRAWING_OR_WATERCOLOUR = 14
        private const val PRINT = 18

        val Paintings = ChicagoScope(ArtSource.Chicago, listOf(PAINTING), ChicagoFeatured.Boosted)

        /** Only five photographs are boosted, so the featured set is a search. */
        val Photographs =
            ChicagoScope(ArtSource.ChicagoPhotographs, listOf(PHOTOGRAPH), ChicagoFeatured.Search("landscape"))

        /** Only 20 are boosted, and most of what a search for landscapes finds is brown pen sketches. */
        val Drawings = ChicagoScope(
            source = ArtSource.ChicagoDrawings,
            types = listOf(DRAWING_OR_WATERCOLOUR, PRINT),
            featured = ChicagoFeatured.Works(
                // Watercolours by Homer, Sargent and others in turn with Hiroshige's and Hokusai's prints.
                "16776,25613,38666,10926,145823,18416,14792,11054,16815,11050,16834,10936,16821,10932," +
                    "189152,18278,16800,19040,16785,4371,14837,4368,16791,4374,183043,4378,181521,18307," +
                    "186417,25242,187065,11311,53231,159071,31615,57987,43678,16812,16837",
            ),
        )
    }
}

/** What a [ChicagoScope] shows before any search. */
sealed interface ChicagoFeatured {
    /** The museum's best-known works, which it calls boosted. */
    data object Boosted : ChicagoFeatured

    /** What matches [words]. */
    class Search(val words: String) : ChicagoFeatured

    /** The works numbered [ids], divided by commas, in that order. */
    class Works(val ids: String) : ChicagoFeatured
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
        val featured = scope.featured
        return when {
            query.isNotEmpty() -> search(batch, PAGE_SIZE) { matching(query) }
            featured is ChicagoFeatured.Search -> search(batch, PAGE_SIZE) { matching(featured.words) }
            featured is ChicagoFeatured.Works -> ArtPage(worksNumbered(featured.ids), hasMore = false)
            else -> search(batch, MAX_BATCH) { parameter("query[bool][filter][2][term][is_boosted]", true) }
        }
    }

    private suspend fun search(batch: Int, size: Int, filter: HttpRequestBuilder.() -> Unit): ArtPage {
        val answer = http.getJson<ChicagoPageDto>("$API/artworks/search") {
            freeWorksOf(scope)
            filter()
            parameter("fields", FIELDS)
            parameter("limit", size)
            parameter("page", batch + 1)
        }
        val works = answer.data.mapNotNull { it.toArtworkOrNull(scope.source) }.wideFirst()
        // The API refuses to go past its first 1,000 results.
        val hasMore = batch + 1 < answer.pagination.totalPages && (batch + 2) * size <= MAX_RESULTS
        return ArtPage(works, hasMore)
    }

    /** The API answers in an order of its own, so they are put back into the one of [ids]. */
    private suspend fun worksNumbered(ids: String): List<Artwork> {
        val answer = http.getJson<ChicagoPageDto>("$API/artworks") {
            parameter("ids", ids)
            parameter("fields", FIELDS)
            parameter("limit", MAX_BATCH)
        }
        val works = answer.data.mapNotNull { it.toArtworkOrNull(scope.source) }.associateBy { it.id }
        return ids.split(',').mapNotNull { works[it] }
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

/**
 * The IIIF server's largest size, on the long side. It takes this one and a few [WIDTHS], and answers 403 to any other,
 * to a part of a picture and to some scans that are narrower than the width asked for (tried on 2026-12-25).
 */
private const val MAX_IMAGE_SIZE = 3000

private const val MIDDLE_WIDTH = 843
private const val NARROW_WIDTH = 400
private const val NARROWEST_WIDTH = 200

/** The widths the server knows, up to the one a preview needs. */
private val WIDTHS = listOf(PREVIEW_WIDTH, MIDDLE_WIDTH, THUMBNAIL_WIDTH, NARROW_WIDTH, NARROWEST_WIDTH)

/** The largest width the server knows that is no more than [wanted], nor than this scan's own. */
private fun PixelSize.servedWidth(wanted: Int): Int =
    WIDTHS.firstOrNull { it <= wanted && (width == 0 || it <= width) } ?: NARROWEST_WIDTH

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
        thumbnailUrl = "$image/${scan.servedWidth(THUMBNAIL_WIDTH)},/0/default.jpg",
        objectUrl = "$PAGES/$id",
        previewUrl = "$image/${scan.servedWidth(PREVIEW_WIDTH)},/0/default.jpg",
        width = size.width,
        height = size.height,
    )
}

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
