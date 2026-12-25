package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which part of The Met a [MetClient] reads, and what it shows first. */
class MetScope private constructor(
    val source: ArtSource,
    /** The filters every search sends, on top of the ones for open access and an image. */
    val filters: Map<String, String>,
    /** The featured set, where it comes with the app. */
    val featured: List<Artwork>,
    /** The search that stands for the featured set where [featured] is empty. */
    val featuredSearch: String,
) {
    companion object {
        val Paintings = MetScope(
            source = ArtSource.Met,
            filters = mapOf("medium" to "Paintings"),
            featured = MetCuratedArtworks.artworks,
            featuredSearch = "",
        )

        /** The Photographs department (19). */
        val Photographs = MetScope(
            source = ArtSource.MetPhotographs,
            filters = mapOf("departmentId" to "19"),
            featured = emptyList(),
            featuredSearch = "landscape",
        )
    }
}

/**
 * The Metropolitan Museum of Art's Collection API (Open Access, CC0, no key). A search at `/v1.1/search` answers with
 * object numbers only, and each object's record is a request of its own at `/v1/objects/{number}`. The API answers 403
 * after some 80 quick requests (seen on 2026-12-25), so the featured paintings come with the app.
 *
 * Its records give no picture size. There are two copies of each picture: the original, about 4000 px and up to 8 MB,
 * and one that fits into 600 x 625 px, which has to do for the preview too.
 */
class MetClient(private val http: HttpClient, private val scope: MetScope = MetScope.Paintings) :
    LookupCollection<Int>(scope.source, scope.featured) {
    override suspend fun search(query: String, batch: Int): Keys<Int> {
        val answer = http.getJson<MetSearchDto>("$API/v1.1/search") {
            parameter("hasImages", true)
            // Without it three in four photographs found were still in copyright (2026-12-20).
            parameter("openAccess", true)
            scope.filters.forEach { (name, value) -> parameter(name, value) }
            parameter("q", query.ifEmpty { scope.featuredSearch })
            parameter("limit", SEARCH_BATCH)
            parameter("offset", batch * SEARCH_BATCH)
        }
        return Keys(answer.objectIDs, hasMore = (batch + 1) * SEARCH_BATCH < answer.total)
    }

    override suspend fun fetch(key: Int): Artwork? {
        val response = http.get("$API/v1/objects/$key")
        if (response.status == HttpStatusCode.NotFound) return null
        return response.bodyAsJson<MetObjectDto>().toArtworkOrNull(scope.source)
    }

    private companion object {
        const val API = "https://collectionapi.metmuseum.org/public/collection"

        /** Object numbers asked for at once: enough for five pages of lookups. */
        const val SEARCH_BATCH = 60
    }
}

/** The artwork the record describes, or null when it is not public domain or has no image. */
internal fun MetObjectDto.toArtworkOrNull(source: ArtSource): Artwork? {
    if (!isPublicDomain || primaryImage.isBlank()) return null
    return Artwork(
        source = source,
        id = objectId.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artistDisplayName.ifBlank { "Unknown artist" },
        date = objectDate,
        medium = medium,
        // More lines give the frame's size and the like.
        dimensions = dimensions.lineSequence().first().trim(),
        imageUrl = primaryImage,
        thumbnailUrl = primaryImageSmall.ifBlank { primaryImage },
        objectUrl = objectURL,
    )
}

@Serializable
internal data class MetSearchDto(val total: Int = 0, val objectIDs: List<Int> = emptyList())

@Serializable
internal data class MetObjectDto(
    @SerialName("objectID") val objectId: Int = 0,
    val title: String = "",
    val artistDisplayName: String = "",
    val objectDate: String = "",
    val primaryImage: String = "",
    val primaryImageSmall: String = "",
    val isPublicDomain: Boolean = false,
    val objectURL: String = "",
    val medium: String = "",
    val dimensions: String = "",
)
