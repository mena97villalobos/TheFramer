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
 * The Cleveland Museum of Art Open Access API (no key). Every request asks for CC0 paintings with an image, so each
 * result is free to use. Images are the "print" JPEG, about 3400 px on the long side.
 */
class ClevelandClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Cleveland

    private val featuredLock = Mutex()
    private var featuredCache: List<Artwork>? = null

    /** The museum's highlighted paintings, landscape ones first. */
    override suspend fun featured(): GalleryResult<List<Artwork>> = featuredLock.withLock {
        featuredCache?.let { return GalleryResult.Success(it) }
        val result = fetch(highlight = true, query = null, limit = HIGHLIGHT_LIMIT)
        if (result is GalleryResult.Success) {
            val ordered = result.value.sortedByDescending { it.isLandscape }.map { it.artwork }
            featuredCache = ordered.take(GALLERY_SEARCH_LIMIT)
            GalleryResult.Success(featuredCache.orEmpty())
        } else {
            result as GalleryResult.Failure
        }
    }

    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        return when (val result = fetch(highlight = false, query = term, limit = GALLERY_SEARCH_LIMIT)) {
            is GalleryResult.Success -> GalleryResult.Success(result.value.map { it.artwork })
            is GalleryResult.Failure -> result
        }
    }

    private suspend fun fetch(highlight: Boolean, query: String?, limit: Int): GalleryResult<List<Found>> =
        guardedGallery {
            val response = http.get("$baseUrl/artworks/") {
                parameter("cc0", 1)
                parameter("has_image", 1)
                parameter("type", "Painting")
                if (highlight) parameter("highlight", 1)
                if (query != null) parameter("q", query)
                parameter("limit", limit)
            }
            response.requireGallerySuccess()
            response.body<ClevelandPageDto>().data.mapNotNull { it.toFoundOrNull() }
        }

    companion object {
        const val BASE_URL = "https://openaccess-api.clevelandart.org/api"

        /** All of the museum's highlighted paintings (63 on 2026-12-19), so the landscape ones can come first. */
        const val HIGHLIGHT_LIMIT = 100
    }
}

private class Found(val artwork: Artwork, val isLandscape: Boolean)

@Serializable
internal data class ClevelandPageDto(val data: List<ClevelandArtworkDto> = emptyList())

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

private fun ClevelandArtworkDto.toFoundOrNull(): Found? {
    val print = images?.print?.takeIf { it.url.isNotBlank() && license == "CC0" } ?: return null
    val artwork = Artwork(
        source = ArtSource.Cleveland,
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
        thumbnailUrl = images.web?.url?.takeIf { it.isNotBlank() } ?: print.url,
        objectUrl = url,
    )
    val width = print.width?.toIntOrNull() ?: 0
    val height = print.height?.toIntOrNull() ?: 0
    return Found(artwork, isLandscape = width >= height)
}
