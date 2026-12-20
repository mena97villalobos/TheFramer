package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * The Wellcome Collection catalogue's image search (api.wellcomecollection.org, no key): prints, drawings and
 * watercolours. Results are filtered to the Public Domain Mark and CC0, and each artwork carries its own licence.
 * Images come from Wellcome's IIIF server at up to 3840 px on the long side. Several images can belong to one work,
 * so an artwork's id is the image's, not the work's.
 */
class WellcomeClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Wellcome

    private val featuredLock = Mutex()
    private var featuredCache: List<Artwork>? = null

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
        val response = http.get("$baseUrl/images") {
            parameter("query", term)
            parameter("locations.license", "pdm,cc-0")
            parameter("include", "source.contributors")
            parameter("pageSize", PAGE_SIZE)
        }
        response.requireGallerySuccess()
        response.body<WellcomePageDto>().results
            .mapNotNull { image -> image.toArtworkOrNull()?.let { artwork -> (image.aspectRatio ?: 0.0) to artwork } }
            .sortedByDescending { (aspectRatio, _) -> aspectRatio >= 1.0 }
            .take(GALLERY_SEARCH_LIMIT)
            .map { (_, artwork) -> artwork }
    }

    companion object {
        const val BASE_URL = "https://api.wellcomecollection.org/catalogue/v2"
        const val FEATURED_TERM = "landscape"

        /** Results asked for per search, so landscape images can lead a full page. */
        const val PAGE_SIZE = 40
    }
}

private const val IIIF_SIZE = 3840
private const val THUMBNAIL_WIDTH = 400
private const val WORKS_URL = "https://wellcomecollection.org/works"

private val LICENSES = mapOf("pdm" to PUBLIC_DOMAIN_MARK, "cc-0" to CC0)

internal fun WellcomeImageDto.toArtworkOrNull(): Artwork? {
    val location = locations.firstOrNull { it.url.endsWith("/info.json") }
    val license = LICENSES[location?.license?.id]
    val work = source?.takeIf { it.id.isNotBlank() && id.isNotBlank() }
    return if (location == null || license == null || work == null) {
        null
    } else {
        artwork(location.url.removeSuffix("/info.json"), license, work)
    }
}

private fun WellcomeImageDto.artwork(image: String, license: String, work: WellcomeWorkDto): Artwork {
    val people = work.contributors.filter { it.agent.type == "Person" }
    val artist = (people.firstOrNull { it.primary } ?: people.firstOrNull())?.agent?.label
    return Artwork(
        source = ArtSource.Wellcome,
        id = id,
        title = work.title.trim().removeSuffix(".").ifBlank { "Untitled" },
        artist = artist?.trim()?.removeSuffix(".")?.takeIf { it.isNotBlank() } ?: "Unknown artist",
        date = "",
        medium = "",
        dimensions = "",
        imageUrl = "$image/full/!$IIIF_SIZE,$IIIF_SIZE/0/default.jpg",
        thumbnailUrl = "$image/full/$THUMBNAIL_WIDTH,/0/default.jpg",
        objectUrl = "$WORKS_URL/${work.id}/images?id=$id",
        license = license,
    )
}

@Serializable
internal data class WellcomePageDto(val results: List<WellcomeImageDto> = emptyList())

@Serializable
internal data class WellcomeImageDto(
    val id: String = "",
    val aspectRatio: Double? = null,
    val locations: List<WellcomeLocationDto> = emptyList(),
    val source: WellcomeWorkDto? = null,
)

@Serializable
internal data class WellcomeLocationDto(val url: String = "", val license: WellcomeLicenseDto? = null)

@Serializable
internal data class WellcomeLicenseDto(val id: String = "")

@Serializable
internal data class WellcomeWorkDto(
    val id: String = "",
    val title: String = "",
    val contributors: List<WellcomeContributorDto> = emptyList(),
)

@Serializable
internal data class WellcomeContributorDto(
    val agent: WellcomeAgentDto = WellcomeAgentDto(),
    val primary: Boolean = false,
)

@Serializable
internal data class WellcomeAgentDto(val label: String = "", val type: String = "")
