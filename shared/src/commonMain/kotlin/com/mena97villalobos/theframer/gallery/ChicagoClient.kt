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
 * Which artworks a [ChicagoClient] reads: the [source] it reports, the museum's artwork type, and the search that
 * stands in for a featured set. A null [featuredQuery] features the museum's boosted (best-known) works instead.
 */
class ChicagoScope(val source: ArtSource, val artworkTypeId: Int, val featuredQuery: String?) {
    companion object {
        val Paintings = ChicagoScope(ArtSource.Chicago, artworkTypeId = 1, featuredQuery = null)

        /** Photographs (type 2). Only five are boosted, so the featured set is a landscape search. */
        val Photographs = ChicagoScope(ArtSource.ChicagoPhotographs, artworkTypeId = 2, featuredQuery = "landscape")
    }
}

/**
 * The Art Institute of Chicago public API (no key). Requests are filtered to public-domain works of the [scope]'s
 * type, whose images are CC0. Images come from its IIIF server, which serves at most 3000 px (3840 is refused). The
 * server challenges curl's User-Agent; OkHttp's default passes.
 */
class ChicagoClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
    private val iiifUrl: String = IIIF_URL,
    private val scope: ChicagoScope = ChicagoScope.Paintings,
) : ArtCollection {
    override val source: ArtSource = scope.source

    private val featuredLock = Mutex()
    private var featuredCache: List<Artwork>? = null

    /** The scope's featured works (boosted, or its featured search), landscape ones first. */
    override suspend fun featured(): GalleryResult<List<Artwork>> = featuredLock.withLock {
        featuredCache?.let { return GalleryResult.Success(it) }
        val query = scope.featuredQuery
        when (val result = fetch(query = query, boosted = query == null, limit = BOOSTED_LIMIT)) {
            is GalleryResult.Success -> {
                val ordered = result.value.sortedByDescending { it.isLandscape }.map { it.toArtwork() }
                featuredCache = ordered.take(GALLERY_SEARCH_LIMIT)
                GalleryResult.Success(featuredCache.orEmpty())
            }

            is GalleryResult.Failure -> result
        }
    }

    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        return when (val result = fetch(query = term, boosted = false, limit = GALLERY_SEARCH_LIMIT)) {
            is GalleryResult.Success -> GalleryResult.Success(result.value.map { it.toArtwork() })
            is GalleryResult.Failure -> result
        }
    }

    private suspend fun fetch(query: String?, boosted: Boolean, limit: Int): GalleryResult<List<ChicagoArtworkDto>> =
        guardedGallery {
            val response = http.get("$baseUrl/artworks/search") {
                if (query != null) parameter("q", query)
                parameter("$MUST[term][is_public_domain]", true)
                parameter("$MUST[term][artwork_type_id]", scope.artworkTypeId)
                if (boosted) parameter("$MUST[term][is_boosted]", true)
                parameter("fields", FIELDS)
                parameter("limit", limit)
            }
            response.requireGallerySuccess()
            response.body<ChicagoPageDto>().data.filter { it.isPublicDomain && !it.imageId.isNullOrBlank() }
        }

    private val ChicagoArtworkDto.isLandscape: Boolean
        get() = (thumbnail?.width ?: 0) >= (thumbnail?.height ?: 0)

    private fun ChicagoArtworkDto.toArtwork(): Artwork = Artwork(
        source = source,
        id = id.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artistTitle?.takeIf { it.isNotBlank() }
            ?: artistDisplay?.lineSequence()?.firstOrNull()?.substringBefore(" (")?.takeIf { it.isNotBlank() }
            ?: "Unknown artist",
        date = dateDisplay.orEmpty(),
        medium = mediumDisplay.orEmpty(),
        dimensions = dimensions.orEmpty(),
        imageUrl = "$iiifUrl/$imageId/full/!$MAX_IMAGE_SIZE,$MAX_IMAGE_SIZE/0/default.jpg",
        thumbnailUrl = "$iiifUrl/$imageId/full/$THUMBNAIL_WIDTH,/0/default.jpg",
        objectUrl = "$WEBSITE_URL/artworks/$id",
    )

    companion object {
        const val BASE_URL = "https://api.artic.edu/api/v1"
        const val IIIF_URL = "https://www.artic.edu/iiif/2"
        private const val WEBSITE_URL = "https://www.artic.edu"
        private const val MUST = "query[bool][must][]"
        private const val FIELDS =
            "id,title,artist_title,artist_display,date_display,medium_display,dimensions,image_id,is_public_domain," +
                "thumbnail"

        /** The IIIF server's largest size: 3000 px on the long side. */
        private const val MAX_IMAGE_SIZE = 3000
        private const val THUMBNAIL_WIDTH = 400

        /**
         * Featured candidates to choose from (120 boosted public-domain paintings exist on 2026-12-19), so landscape
         * ones can lead.
         */
        const val BOOSTED_LIMIT = 60
    }
}

@Serializable
internal data class ChicagoPageDto(val data: List<ChicagoArtworkDto> = emptyList())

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
