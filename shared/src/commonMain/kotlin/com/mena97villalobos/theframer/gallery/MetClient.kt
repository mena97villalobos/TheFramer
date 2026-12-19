package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.JsonConvertException
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val REQUEST_TIMEOUT_MS = 15_000L
private const val CONNECT_TIMEOUT_MS = 8_000L

/** The one client the app uses: JSON, with timeouts, on the platform's default engine (OkHttp on Android). */
fun createMetHttpClient(): HttpClient = HttpClient { configureMetClient() }

internal fun HttpClientConfig<*>.configureMetClient() {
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
) {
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
    suspend fun artworks(ids: List<Int>): GalleryResult<List<Artwork>> {
        if (ids.isEmpty()) return GalleryResult.Success(emptyList())
        val results = coroutineScope { ids.map { async { artwork(it) } }.awaitAll() }
        val found = results.mapNotNull { (it as? GalleryResult.Success)?.value }
        val firstFailure = results.filterIsInstance<GalleryResult.Failure>().firstOrNull()
        return if (found.isEmpty() && firstFailure != null && firstFailure.error != GalleryError.Malformed) {
            firstFailure
        } else {
            GalleryResult.Success(found)
        }
    }

    /** Public-domain artworks matching [query], from the first [SEARCH_LIMIT] hits that have images. */
    suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        val ids = permits.withPermit {
            guarded {
                val response = http.get("$baseUrl/v1.1/search") {
                    parameter("hasImages", "true")
                    parameter("medium", "Paintings")
                    parameter("q", term)
                    parameter("limit", SEARCH_LIMIT)
                    parameter("offset", 0)
                }
                response.requireSuccess()
                response.body<MetSearchDto>().objectIDs.orEmpty().take(SEARCH_LIMIT)
            }
        }
        return when (ids) {
            is GalleryResult.Failure -> ids
            is GalleryResult.Success -> artworks(ids.value)
        }
    }

    fun close() = http.close()

    private suspend fun fetchObject(id: Int): GalleryResult<Artwork?> = guarded {
        val response = http.get("$baseUrl/v1/objects/$id")
        if (response.status == HttpStatusCode.NotFound) return@guarded null
        response.requireSuccess()
        response.body<MetObjectDto>().toArtworkOrNull()
    }

    private suspend fun <T> guarded(block: suspend () -> T): GalleryResult<T> =
        runCatching { block() }.fold(
            onSuccess = { GalleryResult.Success(it) },
            onFailure = { failure ->
                if (failure is CancellationException) throw failure
                GalleryResult.Failure(classify(failure))
            },
        )

    private fun HttpResponse.requireSuccess() {
        if (!status.isSuccess()) throw GalleryFailure(GalleryError.Server)
    }

    companion object {
        const val BASE_URL = "https://collectionapi.metmuseum.org/public/collection"
        const val MAX_CONCURRENT = 4
        const val SEARCH_LIMIT = 20
    }
}

private class GalleryFailure(val error: GalleryError) : Exception()

private fun classify(error: Throwable): GalleryError = when (error) {
    is GalleryFailure -> error.error
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> GalleryError.Timeout
    is SerializationException, is JsonConvertException -> GalleryError.Malformed
    else -> GalleryError.Network
}
