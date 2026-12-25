package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

/**
 * The Wellcome Collection catalogue's image search (api.wellcomecollection.org, no key): prints, drawings and
 * watercolours. Results are filtered to the Public Domain Mark and CC0, and each artwork carries its own licence.
 * Images come from Wellcome's IIIF server at up to 3840 px on the long side; it can take half a minute over one it
 * has not drawn lately, so the smaller copies are the 1024 px ones it keeps ready. Several images can belong to one
 * work, so an artwork's id is the image's, not the work's.
 */
class WellcomeClient(private val http: HttpClient) : PagedCollection(ArtSource.Wellcome) {
    override suspend fun load(query: String, batch: Int): ArtPage {
        val answer = http.getJson<WellcomePageDto>("$API/images") {
            parameter("query", query.ifEmpty { FEATURED_SEARCH })
            parameter("locations.license", LICENSES.keys.joinToString(","))
            parameter("include", "source.contributors")
            parameter("pageSize", BATCH)
            parameter("page", batch + 1)
        }
        val works = answer.results
            .mapNotNull { image -> image.toArtworkOrNull()?.let { artwork -> (image.aspectRatio ?: 0.0) to artwork } }
            .sortedByDescending { (aspectRatio, _) -> aspectRatio >= 1.0 }
        return ArtPage(works.map { (_, artwork) -> artwork }, hasMore = batch + 1 < answer.totalPages)
    }

    private companion object {
        const val API = "https://api.wellcomecollection.org/catalogue/v2"
        const val FEATURED_SEARCH = "landscape"

        /** Two pages' worth, so that landscape images can lead the first. */
        const val BATCH = 40
    }
}

private const val IMAGES = "https://iiif.wellcomecollection.org"

/** The largest copy the server keeps ready, on its long side. */
private const val READY_SIZE = 1024
private const val WORKS_URL = "https://wellcomecollection.org/works"

private val LICENSES = mapOf("pdm" to PUBLIC_DOMAIN_MARK, "cc-0" to CC0)

internal fun WellcomeImageDto.toArtworkOrNull(): Artwork? {
    val location = locations.firstOrNull { it.url.startsWith("$IMAGES/image/") && it.url.endsWith("/info.json") }
    val license = LICENSES[location?.license?.id]
    val work = source?.takeIf { it.id.isNotBlank() && id.isNotBlank() }
    return if (location == null || license == null || work == null) {
        null
    } else {
        artwork(location.url.removePrefix("$IMAGES/image/").removeSuffix("/info.json"), license, work)
    }
}

private fun WellcomeImageDto.artwork(image: String, license: String, work: WellcomeWorkDto): Artwork {
    val ready = "$IMAGES/thumbs/$image/full/!$READY_SIZE,$READY_SIZE/0/default.jpg"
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
        imageUrl = "$IMAGES/image/$image/full/!$PANEL_LONG_SIDE,$PANEL_LONG_SIDE/0/default.jpg",
        thumbnailUrl = ready,
        objectUrl = "$WORKS_URL/${work.id}/images?id=$id",
        license = license,
    )
}

@Serializable
internal data class WellcomePageDto(
    val totalPages: Int = 0,
    @Serializable(with = ReadableRecords::class) val results: List<WellcomeImageDto> = emptyList(),
)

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
