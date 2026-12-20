package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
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
 * The User-Agent of every gallery request, image downloads included: the HTTP library's own, "okhttp/<version>" on
 * Android. The Art Institute of Chicago's image server answers Ktor's default ("Ktor client"), curl's and a browser's
 * with a Cloudflare challenge page instead of the image (seen on 2026-12-20), and lets OkHttp's through.
 */
internal expect val galleryUserAgent: String

/** The one HTTP client every museum shares: JSON, with timeouts and [galleryUserAgent], on the default engine. */
fun createGalleryHttpClient(): HttpClient = HttpClient { configureGalleryClient() }

internal fun HttpClientConfig<*>.configureGalleryClient() {
    install(UserAgent) { agent = galleryUserAgent }
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
    }
}

/**
 * Which part of The Met a [MetClient] reads: the [source] it reports, the filters every search sends, and the search
 * that stands in for a featured set when the client has no curated ids.
 */
class MetScope(
    val source: ArtSource,
    val searchParameters: Map<String, String>,
    val featuredQuery: String,
) {
    companion object {
        val Paintings = MetScope(ArtSource.Met, mapOf("medium" to "Paintings"), featuredQuery = "landscape")

        /**
         * The Photographs department (19). `openAccess=true` keeps the search to public-domain objects: without it,
         * about three in four photographs a search returned on 2026-12-20 were still in copyright.
         */
        val Photographs = MetScope(
            ArtSource.MetPhotographs,
            mapOf("departmentId" to "19", "openAccess" to "true"),
            featuredQuery = "landscape",
        )
    }
}

/**
 * The Metropolitan Museum of Art Collection API (Open Access, CC0, no key). Object details come from
 * `/v1/objects/{id}`; search from `/v1.1/search` (the v1 search endpoint was retired on 2026-10-01).
 * At most [maxConcurrent] requests are in flight. Successful lookups are cached in memory. The featured set is
 * [featuredIds] when there are any, otherwise the [scope]'s featured search.
 */
class MetClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
    maxConcurrent: Int = MAX_CONCURRENT,
    private val featuredIds: List<Int> = CuratedArtworks.ids,
    private val scope: MetScope = MetScope.Paintings,
) : ArtCollection {
    override val source: ArtSource = scope.source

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

    override suspend fun featured(): GalleryResult<List<Artwork>> =
        if (featuredIds.isNotEmpty()) artworks(featuredIds) else search(scope.featuredQuery)

    /** Public-domain artworks matching [query], from the first [SEARCH_LIMIT] hits that have images. */
    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        val ids = permits.withPermit {
            guardedGallery {
                val response = http.get("$baseUrl/v1.1/search") {
                    parameter("hasImages", "true")
                    scope.searchParameters.forEach { (name, value) -> parameter(name, value) }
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
        response.body<MetObjectDto>().toArtworkOrNull(source)
    }

    companion object {
        const val BASE_URL = "https://collectionapi.metmuseum.org/public/collection"
        const val MAX_CONCURRENT = 4
        const val SEARCH_LIMIT = GALLERY_SEARCH_LIMIT
    }
}
