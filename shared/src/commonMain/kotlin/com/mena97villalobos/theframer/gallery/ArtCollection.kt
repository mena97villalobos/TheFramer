package com.mena97villalobos.theframer.gallery

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException

/**
 * One source's works: a starting selection and a search, a page at a time. Implementations never throw; a failure
 * comes back as [GalleryResult.Failure]. Only artworks whose image is free to use are returned.
 */
interface ArtCollection {
    val source: ArtSource

    /** Whether a page costs one request. The others (one request per work) are asked last and never in a burst. */
    val quick: Boolean get() = true

    /** How long a page may take, in milliseconds, before the source counts as not answering. */
    val limitMillis: Long get() = SOURCE_LIMIT_MS

    /**
     * Page [page] (from 0) of what matches [query], or of the featured set when it is blank. A page past the last one
     * is empty.
     */
    suspend fun page(query: String, page: Int): GalleryResult<ArtPage>
}

/**
 * One page of artworks; [hasMore] says whether asking for the next page is worth it, and [failed] how many of its
 * works could not be loaded, for sources that ask for each work on its own.
 */
data class ArtPage(val artworks: List<Artwork>, val hasMore: Boolean, val failed: Int = 0)

/** Stops a page for a reason the user is told. */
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

internal fun classifyGalleryError(error: Throwable): GalleryError = when (error) {
    is GalleryFailure -> error.error
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> GalleryError.Timeout
    is SerializationException -> GalleryError.Malformed
    else -> GalleryError.Network
}

/** How many times wider than high a picture must be to count as clearly wide. */
private const val CLEARLY_WIDE = 1.2

/** Clearly wide pictures first, for the TV is wide; otherwise in the order they came. */
internal fun List<Artwork>.wideFirst(): List<Artwork> {
    val (wide, others) = partition { it.height > 0 && it.width >= CLEARLY_WIDE * it.height }
    return wide + others
}

/** The first of each list, then the second of each, and so on. */
internal fun <T> interleave(lists: List<List<T>>): List<T> {
    val longest = lists.maxOfOrNull { it.size } ?: 0
    return (0 until longest).flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
}

/** What [asks] bring, all asked at once; the failure of the first when not one of them answers. */
internal suspend fun <T> askAll(asks: List<suspend () -> T>): List<T> {
    val answers = coroutineScope { asks.map { ask -> async { guardedGallery(ask) } }.awaitAll() }
    val found = answers.filterIsInstance<GalleryResult.Success<T>>().map { it.value }
    val failure = answers.firstNotNullOfOrNull { it as? GalleryResult.Failure }
    if (found.isEmpty() && failure != null) throw GalleryFailure(failure.error)
    return found
}
