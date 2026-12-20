package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json

private const val REQUEST_TIMEOUT_MS = 15_000L
private const val CONNECT_TIMEOUT_MS = 8_000L

/**
 * The one HTTP client every museum shares: JSON, with timeouts, on the platform's default engine (OkHttp on Android,
 * whose default User-Agent the Art Institute of Chicago's image server accepts; curl's is challenged).
 */
fun createGalleryHttpClient(): HttpClient = HttpClient { configureGalleryClient() }

internal fun HttpClientConfig<*>.configureGalleryClient() {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
    }
}

/**
 * The Metropolitan Museum of Art Collection API (Open Access, CC0, no key). Object details come from
 * `/v1/objects/{id}`; search from `/v1.1/search` (the v1 search endpoint was retired on 2026-10-01).
 * At most [maxConcurrent] requests are in flight. Successful lookups are cached in memory.
 */
class MetClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
    maxConcurrent: Int = MAX_CONCURRENT,
    private val featuredIds: List<Int> = CuratedArtworks.ids,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Met

    private val permits = Semaphore(maxConcurrent)
    private val cacheLock = Mutex()
    private val cache = mutableMapOf<Int, Artwork?>()

    /** The artwork with [id]; Success(null) when it is not public domain or has no image. */
    suspend fun artwork(id: Int): GalleryResult<Artwork?> {
        cacheLock.withLock { if (cache.containsKey(id)) return GalleryResult.Success(cache[id]) }
        val result = permits.withPermit { fetchObject(id) }
        if (result is GalleryResult.Success) cacheLock.withLock { cache[id] = result.value }
        return result
    }

    /** The public-domain artworks among [ids], in order. Failure only when nothing could be loaded at all. */
    suspend fun artworks(ids: List<Int>): GalleryResult<List<Artwork>> = collectArtworks(ids) { artwork(it) }

    override suspend fun featured(): GalleryResult<List<Artwork>> = artworks(featuredIds)

    /** Public-domain artworks matching [query], from the first [SEARCH_LIMIT] hits that have images. */
    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        val ids = permits.withPermit {
            guardedGallery {
                val response = http.get("$baseUrl/v1.1/search") {
                    parameter("hasImages", "true")
                    parameter("medium", "Paintings")
                    parameter("q", term)
                    parameter("limit", SEARCH_LIMIT)
                    parameter("offset", 0)
                }
                response.requireGallerySuccess()
                response.body<MetSearchDto>().objectIDs.orEmpty().take(SEARCH_LIMIT)
            }
        }
        return when (ids) {
            is GalleryResult.Failure -> ids
            is GalleryResult.Success -> artworks(ids.value)
        }
    }

    fun close() = http.close()

    private suspend fun fetchObject(id: Int): GalleryResult<Artwork?> = guardedGallery {
        val response = http.get("$baseUrl/v1/objects/$id")
        if (response.status == HttpStatusCode.NotFound) return@guardedGallery null
        response.requireGallerySuccess()
        response.body<MetObjectDto>().toArtworkOrNull()
    }

    companion object {
        const val BASE_URL = "https://collectionapi.metmuseum.org/public/collection"
        const val MAX_CONCURRENT = 4
        const val SEARCH_LIMIT = GALLERY_SEARCH_LIMIT
    }
}
