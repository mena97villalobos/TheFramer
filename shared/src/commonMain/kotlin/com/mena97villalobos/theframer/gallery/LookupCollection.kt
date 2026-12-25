package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** How many works a page of these sources looks up. */
internal const val LOOKUPS_PER_PAGE = 12

/** How many lookups run at once. */
internal const val LOOKUPS_AT_ONCE = 4

/** How long a page may take, search included: less than the 20 s the gallery waits, so what arrived is shown. */
internal const val LOOKUP_PAGE_LIMIT_MS = 18_000L

/**
 * A source whose search answers with keys only, so that each work of a page costs a request of its own. [quick] says
 * no because of those searches, even where the [featured] set comes with the app and costs nothing.
 *
 * At most [LOOKUPS_AT_ONCE] lookups run at a time, and a work is looked up once a session. One that fails is tried
 * once more, except when the source refuses: then no further one is sent. A page takes at most
 * [LOOKUP_PAGE_LIMIT_MS]; the works that did not arrive are counted in [ArtPage.failed].
 */
abstract class LookupCollection<K : Any>(source: ArtSource, private val featured: List<Artwork> = emptyList()) :
    PagedCollection(source) {
    final override val quick: Boolean get() = false

    private val turns = Semaphore(LOOKUPS_AT_ONCE)
    private val lock = Mutex()

    /** The works looked up so far, by [Artwork.id]. A featured one needs no lookup, and its record here says more. */
    private val known: MutableMap<String, Artwork?> = featured.associateBy { it.id }.toMutableMap()
    private val searches = RecentMap<String, KeyList<K>>(REMEMBERED_SEARCHES)

    /** Batch [batch] (from 0) of the keys that match [query]; an empty query only comes without a [featured] set. */
    protected abstract suspend fun search(query: String, batch: Int): Keys<K>

    /** The work with [key], its [Artwork.id], or null when it is gone or its image is not free to use. */
    protected abstract suspend fun fetch(key: K): Artwork?

    final override suspend fun load(query: String, batch: Int): ArtPage =
        if (query.isEmpty() && featured.isNotEmpty()) ArtPage(featured, hasMore = false) else lookUp(query, batch)

    private suspend fun lookUp(query: String, batch: Int): ArtPage {
        var keys: Keys<K>? = null
        val answers = mutableMapOf<K, GalleryResult<Artwork?>>()
        withTimeoutOrNull(LOOKUP_PAGE_LIMIT_MS) {
            val wanted = keysOf(query, batch).also { keys = it }
            coroutineScope {
                wanted.keys.forEach { key ->
                    launch {
                        turns.withPermit {
                            val refused = lock.withLock { answers.values.any { it == Refused } }
                            val answer = if (refused) Refused else find(key)
                            lock.withLock { answers[key] = answer }
                        }
                    }
                }
            }
        }
        return keys?.let { summary(it, answers) } ?: throw GalleryFailure(GalleryError.Timeout)
    }

    private fun summary(wanted: Keys<K>, answers: Map<K, GalleryResult<Artwork?>>): ArtPage {
        val works = wanted.keys.mapNotNull { (answers[it] as? GalleryResult.Success)?.value }
        val errors = wanted.keys.mapNotNull { key ->
            when (val answer = answers[key]) {
                null -> GalleryError.Timeout
                is GalleryResult.Failure -> answer.error
                is GalleryResult.Success -> null
            }
        }
        if (works.isEmpty()) {
            val reason = errors.firstOrNull { it != GalleryError.Malformed }
                ?: GalleryError.Malformed.takeIf { errors.isNotEmpty() && errors.size == wanted.keys.size }
            if (reason != null) throw GalleryFailure(reason)
        }
        return ArtPage(works, wanted.hasMore, failed = errors.size)
    }

    private suspend fun find(key: K): GalleryResult<Artwork?> {
        val id = key.toString()
        lock.withLock { if (id in known) return GalleryResult.Success(known[id]) }
        val first = guardedGallery { fetch(key) }
        val answer = if (first is GalleryResult.Failure && first != Refused) guardedGallery { fetch(key) } else first
        if (answer is GalleryResult.Success) lock.withLock { known[id] = answer.value }
        return answer
    }

    /** The keys of page [page]: a search brings more than one page needs, and the rest is kept for the next ones. */
    private suspend fun keysOf(query: String, page: Int): Keys<K> {
        var list = lock.withLock { searches[query] } ?: KeyList()
        while (list.keys.size < (page + 1) * LOOKUPS_PER_PAGE && list.hasMore) {
            val next = search(query, list.batches)
            list = KeyList((list.keys + next.keys).distinct(), list.batches + 1, next.hasMore && next.keys.isNotEmpty())
        }
        if (list.keys.isNotEmpty()) lock.withLock { searches[query] = list }
        val rest = list.keys.drop(page * LOOKUPS_PER_PAGE)
        return Keys(rest.take(LOOKUPS_PER_PAGE), hasMore = rest.size > LOOKUPS_PER_PAGE || list.hasMore)
    }

    /** The keys one search request brought, and whether the source has more. */
    protected class Keys<K>(val keys: List<K>, val hasMore: Boolean)

    private class KeyList<K>(val keys: List<K> = emptyList(), val batches: Int = 0, val hasMore: Boolean = true)

    private companion object {
        val Refused = GalleryResult.Failure(GalleryError.Busy)
    }
}
