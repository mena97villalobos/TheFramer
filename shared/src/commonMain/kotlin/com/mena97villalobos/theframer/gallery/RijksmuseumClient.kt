package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode

/** Which works of the Rijksmuseum a [RijksmuseumClient] reads, and what it shows first. */
class RijksmuseumScope private constructor(
    val source: ArtSource,
    /** The museum's object type. */
    val type: String,
    /** The featured set, which comes with the app. */
    val featured: List<Artwork>,
) {
    companion object {
        val Paintings =
            RijksmuseumScope(ArtSource.Rijksmuseum, "painting", featured = RijksmuseumCuratedArtworks.paintings)
        val Prints =
            RijksmuseumScope(ArtSource.RijksmuseumPrints, "print", featured = RijksmuseumCuratedArtworks.prints)
    }
}

/**
 * The Rijksmuseum's Data Services (no key). Search is the Linked Art Search API at `/search/collection`, asked for
 * works of the [scope]'s type with an image, once by title and once by creator, and answers with identifiers only.
 * Each one is resolved at `/{id}` in the `edm-framed` profile, the one profile that carries the English title
 * alongside rights, image and object number in one request (the `dc` profile has the Dutch title only). Only records
 * whose `edmRights` is the Public Domain Mark or CC0 are kept: `imageAvailable` alone also matches works in
 * copyright. [Artwork.id] is the numeric identifier.
 */
class RijksmuseumClient(
    private val http: HttpClient,
    private val scope: RijksmuseumScope = RijksmuseumScope.Paintings,
) : LookupCollection<Long>(scope.source, scope.featured) {
    /** The title and creator hits in turn: up to 100 of each, which one batch covers. */
    override suspend fun search(query: String, batch: Int): Keys<Long> {
        val hits = askAll(listOf("title", "creator").map { field -> suspend { idsBy(field, query) } })
        return Keys(interleave(hits), hasMore = false)
    }

    private suspend fun idsBy(field: String, words: String): List<Long> {
        val answer = http.getJson<RijksSearchDto>("$API/search/collection") {
            parameter(field, words)
            parameter("type", scope.type)
            parameter("imageAvailable", true)
        }
        return answer.orderedItems.mapNotNull { it.id.substringAfterLast('/').toLongOrNull() }
    }

    override suspend fun fetch(key: Long): Artwork? {
        val response = http.get("$API/$key") {
            parameter("_profile", PROFILE)
            accept(LINKED_DATA_JSON)
        }
        if (response.status == HttpStatusCode.NotFound) return null
        return response.bodyAsJson<RijksRecordDto>().toArtworkOrNull(key.toString(), scope.source)
    }

    private companion object {
        /** Serves both the search and the identifier resolver (`id.rijksmuseum.nl` answers the same paths). */
        const val API = "https://data.rijksmuseum.nl"
        const val PROFILE = "edm-framed"
        val LINKED_DATA_JSON = ContentType("application", "ld+json")
    }
}
