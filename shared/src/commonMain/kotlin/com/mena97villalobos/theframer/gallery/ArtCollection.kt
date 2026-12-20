package com.mena97villalobos.theframer.gallery

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import io.ktor.serialization.JsonConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException

/**
 * One museum's paintings: a starting selection and a search. Implementations never throw; a failure comes back as
 * [GalleryResult.Failure]. Only artworks whose image is free to use (CC0 or public domain) are returned.
 */
interface ArtCollection {
    val source: ArtSource

    /** The paintings shown before any search: a curated or highlighted set, mostly landscape for the 16:9 Frame. */
    suspend fun featured(): GalleryResult<List<Artwork>>

    /** Paintings matching [query]; an empty list for a blank query. */
    suspend fun search(query: String): GalleryResult<List<Artwork>>
}

/** How many results a search asks a museum for. */
internal const val GALLERY_SEARCH_LIMIT = 20

internal class GalleryFailure(val error: GalleryError) : Exception()

/** Runs [block], turning any failure but cancellation into a [GalleryResult.Failure]. */
internal suspend fun <T> guardedGallery(block: suspend () -> T): GalleryResult<T> =
    runCatching { block() }.fold(
        onSuccess = { GalleryResult.Success(it) },
        onFailure = { failure ->
            if (failure is CancellationException) throw failure
            GalleryResult.Failure(classifyGalleryError(failure))
        },
    )

internal fun HttpResponse.requireGallerySuccess() {
    if (!status.isSuccess()) throw GalleryFailure(GalleryError.Server)
}

internal fun classifyGalleryError(error: Throwable): GalleryError = when (error) {
    is GalleryFailure -> error.error
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> GalleryError.Timeout
    is SerializationException, is JsonConvertException -> GalleryError.Malformed
    else -> GalleryError.Network
}

/**
 * The artworks [load] found for each of [keys], in order, dropping keys that have none. Failure only when nothing
 * could be loaded and the cause was not a malformed record.
 */
internal suspend fun <K> collectArtworks(
    keys: List<K>,
    load: suspend (K) -> GalleryResult<Artwork?>,
): GalleryResult<List<Artwork>> {
    if (keys.isEmpty()) return GalleryResult.Success(emptyList())
    val results = coroutineScope {
        keys.map { key -> async { load(key) } }.awaitAll()
    }
    val found = results.mapNotNull { (it as? GalleryResult.Success)?.value }
    val firstFailure = results.filterIsInstance<GalleryResult.Failure>().firstOrNull()
    return if (found.isEmpty() && firstFailure != null && firstFailure.error != GalleryError.Malformed) {
        firstFailure
    } else {
        GalleryResult.Success(found)
    }
}
