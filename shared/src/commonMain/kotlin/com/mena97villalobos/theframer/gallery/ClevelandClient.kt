package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which works of the Cleveland Museum of Art a [ClevelandClient] reads, and which of them it shows first. */
class ClevelandScope private constructor(
    val source: ArtSource,
    /** The museum's artwork types; the API takes one a request. */
    val types: List<String>,
    /** The requests that bring the featured set, by their own parameters. */
    val featured: List<Map<String, String>>,
    /** Whether the featured set keeps to pictures that fill the TV with little lost. */
    val featuresTheTvsShape: Boolean = false,
) {
    companion object {
        /** The museum's highlights: 63 paintings on 2026-12-25. */
        val Paintings = ClevelandScope(
            source = ArtSource.Cleveland,
            types = listOf("Painting"),
            featured = listOf(mapOf("type" to "Painting", "highlight" to "1")),
        )

        /** Its highlights are few here and many of them portraits, so three searches stand in. */
        val Drawings = ClevelandScope(
            source = ArtSource.ClevelandDrawings,
            types = listOf("Print", "Drawing"),
            featured = listOf(
                mapOf("type" to "Print", "q" to "hokusai"),
                mapOf("type" to "Print", "q" to "hiroshige"),
                mapOf("type" to "Drawing", "q" to "watercolor"),
            ),
            featuresTheTvsShape = true,
        )

        /** Only four are highlights, so a search stands in. */
        val Photographs = ClevelandScope(
            source = ArtSource.ClevelandPhotographs,
            types = listOf("Photograph"),
            featured = listOf(mapOf("type" to "Photograph", "q" to "landscape")),
            featuresTheTvsShape = true,
        )
    }
}

/**
 * The Cleveland Museum of Art's Open Access API (no key). Every request asks for CC0 works with an image, so each
 * result is free to use. Images are the "print" JPEG, about 3400 px on the long side.
 */
class ClevelandClient(private val http: HttpClient, private val scope: ClevelandScope = ClevelandScope.Paintings) :
    PagedCollection(scope.source) {
    override suspend fun load(query: String, batch: Int): ArtPage {
        val requests = if (query.isEmpty()) scope.featured else scope.types.map { mapOf("type" to it, "q" to query) }
        val size = if (query.isEmpty()) MAX_BATCH else PAGE_SIZE
        val answers = askAll(requests.map { parameters -> suspend { fetch(parameters, size, batch) } })
        val works = interleave(answers.map { it.artworks }).wideFirst()
        val onlyTvShaped = query.isEmpty() && scope.featuresTheTvsShape
        return ArtPage(
            artworks = if (onlyTvShaped) works.filter { it.hasTheTvsShape() } else works,
            hasMore = answers.any { it.hasMore },
        )
    }

    private suspend fun fetch(parameters: Map<String, String>, size: Int, batch: Int): ArtPage {
        val answer = http.getJson<ClevelandPageDto>("$API/artworks/") {
            parameter("cc0", 1)
            parameter("has_image", 1)
            parameters.forEach { (name, value) -> parameter(name, value) }
            parameter("limit", size)
            parameter("skip", batch * size)
            // Without it a record brings some 5 kB of texts and links nobody reads.
            parameter("fields", FIELDS)
        }
        val works = answer.data.mapNotNull { it.toArtworkOrNull(scope.source) }
        return ArtPage(works, hasMore = (batch + 1) * size < answer.info.total)
    }

    private companion object {
        const val API = "https://openaccess-api.clevelandart.org/api"
        const val MAX_BATCH = 100
        const val FIELDS =
            "id,accession_number,title,creation_date,technique,measurements,url,share_license_status,creators,images"
    }
}

private const val TV_SHAPE_FROM = 1.3
private const val TV_SHAPE_TO = 1.95
private const val TV_SHAPE_MIN_WIDTH = 3000

private fun Artwork.hasTheTvsShape(): Boolean =
    width >= TV_SHAPE_MIN_WIDTH && width.toDouble() / height in TV_SHAPE_FROM..TV_SHAPE_TO

/** The artwork the record describes, or null when its image is missing or not free to use. */
internal fun ClevelandArtworkDto.toArtworkOrNull(source: ArtSource): Artwork? {
    val print = images?.print?.takeIf { it.url.isNotBlank() && license == "CC0" } ?: return null
    val web = images.web?.url?.takeIf { it.isNotBlank() } ?: print.url
    return Artwork(
        source = source,
        id = accessionNumber.ifBlank { id.toString() },
        title = title.ifBlank { "Untitled" },
        // "Claude Monet (French, 1840–1926)": the name alone, as the other museums give it.
        artist = creators.firstOrNull()?.description?.substringBefore(" (")?.trim()
            .orEmpty()
            .ifBlank { "Unknown artist" },
        date = creationDate.orEmpty(),
        medium = technique.orEmpty(),
        dimensions = measurements.orEmpty(),
        imageUrl = print.url,
        // The museum's only smaller copy: 900 px on the long side.
        thumbnailUrl = web,
        objectUrl = url,
        width = print.width?.toIntOrNull() ?: 0,
        height = print.height?.toIntOrNull() ?: 0,
    )
}

@Serializable
internal data class ClevelandPageDto(
    val info: ClevelandInfoDto = ClevelandInfoDto(),
    @Serializable(with = ReadableRecords::class) val data: List<ClevelandArtworkDto> = emptyList(),
)

@Serializable
internal data class ClevelandInfoDto(val total: Int = 0)

@Serializable
internal data class ClevelandArtworkDto(
    val id: Long = 0,
    @SerialName("accession_number") val accessionNumber: String = "",
    val title: String = "",
    @SerialName("creation_date") val creationDate: String? = null,
    val technique: String? = null,
    val measurements: String? = null,
    val url: String = "",
    @SerialName("share_license_status") val license: String = "",
    val creators: List<ClevelandCreatorDto> = emptyList(),
    val images: ClevelandImagesDto? = null,
)

@Serializable
internal data class ClevelandCreatorDto(val description: String = "")

@Serializable
internal data class ClevelandImagesDto(val web: ClevelandImageDto? = null, val print: ClevelandImageDto? = null)

/** Width and height come as strings ("2732"). */
@Serializable
internal data class ClevelandImageDto(val url: String = "", val width: String? = null, val height: String? = null)
