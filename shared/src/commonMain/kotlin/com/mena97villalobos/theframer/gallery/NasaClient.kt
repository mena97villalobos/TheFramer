package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The NASA Image and Video Library (images-api.nasa.gov, no key), images only. A search answers with each item's
 * links: the original (`canonical`), smaller copies and a preview. The original is used when it is a JPEG or PNG
 * (some are TIFF, which Android cannot show); items whose original is known to be under [MIN_LONG_SIDE] px on its
 * long side are dropped, so nothing is upscaled far on a 4K panel. Many links carry no size: those items are kept.
 *
 * NASA's images are generally not subject to US copyright, but the API has no rights field. Items whose text claims
 * a copyright (a "©" or the word) are dropped.
 */
class NasaClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Nasa

    private val featuredLock = Mutex()
    private var featuredCache: List<Artwork>? = null

    /** Nebulae: the term whose results had the most large landscape originals among those tried on 2026-12-20. */
    override suspend fun featured(): GalleryResult<List<Artwork>> = featuredLock.withLock {
        featuredCache?.let { return GalleryResult.Success(it) }
        val result = fetch(FEATURED_TERM)
        if (result is GalleryResult.Success) featuredCache = result.value
        result
    }

    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        return fetch(term)
    }

    private suspend fun fetch(term: String): GalleryResult<List<Artwork>> = guardedGallery {
        val response = http.get("$baseUrl/search") {
            parameter("q", term)
            parameter("media_type", "image")
            parameter("page_size", PAGE_SIZE)
        }
        response.requireGallerySuccess()
        response.body<NasaSearchDto>().collection.items
            .mapNotNull { it.toCandidateOrNull() }
            .sortedByDescending { it.isLandscape }
            .take(GALLERY_SEARCH_LIMIT)
            .map { it.artwork }
    }

    companion object {
        const val BASE_URL = "https://images-api.nasa.gov"
        const val FEATURED_TERM = "nebula"

        /** Results asked for per search, so enough remain after the filters for a full page. */
        const val PAGE_SIZE = 100

        /** Originals known to be smaller than this on their long side are left out. */
        const val MIN_LONG_SIDE = 1920
    }
}

internal class NasaCandidate(val artwork: Artwork, val isLandscape: Boolean)

private val DECODABLE = Regex("""\.(jpe?g|png)$""", RegexOption.IGNORE_CASE)
private val COPYRIGHT = Regex("""©|\bcopyright\b""", RegexOption.IGNORE_CASE)
private const val DETAILS_URL = "https://images.nasa.gov/details"
private const val YEAR_LENGTH = 4

internal fun NasaItemDto.toCandidateOrNull(): NasaCandidate? {
    val data = data.firstOrNull()?.takeIf { it.isUsable() }
    val original = (links.firstOrNull { it.rel == "canonical" } ?: links.firstOrNull { "~orig." in it.href })
        ?.takeIf { it.isUsable() }
    return if (data == null || original == null) null else candidate(data, original)
}

private fun NasaDataDto.isUsable(): Boolean =
    mediaType == "image" && nasaId.isNotBlank() &&
        listOfNotNull(title, description, secondaryCreator, photographer).none { COPYRIGHT.containsMatchIn(it) }

private fun NasaLinkDto.isUsable(): Boolean {
    val knownTooSmall = width != null && height != null && maxOf(width, height) < NasaClient.MIN_LONG_SIDE
    return DECODABLE.containsMatchIn(href) && !knownTooSmall
}

private val HTML_TAG = Regex("<[^>]*>")
private val SPACES = Regex("""\s+""")

/** The first credit the item has, as plain text: some credits carry HTML line breaks. */
private fun NasaDataDto.credit(): String {
    val centre = center?.let { "NASA $it" }
    return listOfNotNull(secondaryCreator, photographer, centre)
        .map { it.replace(HTML_TAG, " ").replace(SPACES, " ").trim() }
        .firstOrNull { it.isNotBlank() && it != "NASA" } ?: "NASA"
}

private fun NasaItemDto.candidate(data: NasaDataDto, original: NasaLinkDto): NasaCandidate {
    val preview = links.firstOrNull { it.rel == "preview" } ?: links.firstOrNull { "~small." in it.href } ?: original
    val size = if (original.width != null && original.height != null) original.width to original.height else null
    val artwork = Artwork(
        source = ArtSource.Nasa,
        id = data.nasaId,
        title = data.title.orEmpty().trim().ifBlank { "Untitled" },
        artist = data.credit(),
        date = data.dateCreated.orEmpty().take(YEAR_LENGTH),
        medium = "",
        dimensions = size?.let { (width, height) -> "$width x $height px" }.orEmpty(),
        imageUrl = original.href.https(),
        thumbnailUrl = preview.href.https(),
        objectUrl = "$DETAILS_URL/${data.nasaId}",
    )
    return NasaCandidate(artwork, isLandscape = size != null && size.first >= size.second)
}

private fun String.https(): String = if (startsWith("http://")) "https://" + removePrefix("http://") else this

@Serializable
internal data class NasaSearchDto(val collection: NasaCollectionDto = NasaCollectionDto())

@Serializable
internal data class NasaCollectionDto(val items: List<NasaItemDto> = emptyList())

@Serializable
internal data class NasaItemDto(
    val data: List<NasaDataDto> = emptyList(),
    val links: List<NasaLinkDto> = emptyList(),
)

@Serializable
internal data class NasaDataDto(
    @SerialName("nasa_id") val nasaId: String = "",
    @SerialName("media_type") val mediaType: String = "",
    val title: String? = null,
    val description: String? = null,
    val center: String? = null,
    @SerialName("date_created") val dateCreated: String? = null,
    @SerialName("secondary_creator") val secondaryCreator: String? = null,
    val photographer: String? = null,
)

@Serializable
internal data class NasaLinkDto(
    val href: String = "",
    val rel: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)
