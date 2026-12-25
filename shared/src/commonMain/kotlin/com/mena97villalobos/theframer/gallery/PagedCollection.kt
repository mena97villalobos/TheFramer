package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** How many works a page holds. */
internal const val PAGE_SIZE = 20

/** With fewer works than this, a page asks a quick source for its next batch as well. */
internal const val ENOUGH_FOR_A_PAGE = 8

/** How many batches one page may take, so that a search whose filters leave nothing ends. */
internal const val MAX_BATCHES_PER_PAGE = 3

/** How long the batches after the first may take. With the first one's own 15 s limit a page ends within 20 s. */
private const val MORE_BATCHES_LIMIT_MS = 4_000L

/** How many searches are remembered, the featured set counting as one. */
internal const val REMEMBERED_SEARCHES = 8

/**
 * What every source does alike, so that a client only says how to ask for its works a batch at a time ([load]).
 *
 * A batch is what one request brings, however many works that is. It is cut into pages of [PAGE_SIZE] without repeating
 * a work, and what does not fit waits for the next page. Pictures too small for the TV are left out
 * ([isSharpEnough]), and so are those of [isOfUndressedChildren]. When few works remain, more batches are asked for to
 * fill the page.
 *
 * The pages of the last [REMEMBERED_SEARCHES] searches are remembered, so coming back to a list asks for nothing. A
 * failure, a page with works missing and an empty featured set are not: asking again asks the source.
 */
abstract class PagedCollection(final override val source: ArtSource) : ArtCollection {
    private val lock = Mutex()
    private val readings = RecentMap<String, Reading>(REMEMBERED_SEARCHES)

    /**
     * Batch [batch] (from 0) of what matches [query], or of the featured set when it is empty; [ArtPage.hasMore] says
     * whether the source has another one. Any exception is a failure of the page, see [classifyGalleryError].
     */
    protected abstract suspend fun load(query: String, batch: Int): ArtPage

    final override suspend fun page(query: String, page: Int): GalleryResult<ArtPage> = guardedGallery {
        val term = query.trim()
        val reading = lock.withLock { readings[term] ?: Reading(term).also { readings[term] = it } }
        reading.page(page)
    }

    /** One search as far as it has been read: its complete pages, and the place each page starts from. */
    private inner class Reading(private val query: String) {
        private val turn = Mutex()
        private val pages = mutableMapOf<Int, ArtPage>()
        private val starts = mutableListOf(Place())

        suspend fun page(index: Int): ArtPage = turn.withLock {
            // A page starts where the one before it stopped, so they are read in order.
            for (earlier in starts.lastIndex until index) read(earlier)
            pages[index] ?: read(index)
        }

        private suspend fun read(index: Int): ArtPage {
            val round = Round(starts[index])
            round.fill()
            val page = round.page()
            val forgettable = page.failed > 0 || (query.isEmpty() && index == 0 && page.artworks.isEmpty())
            // What comes after a page that is read again may repeat its new works, so it is read again too.
            pages.keys.removeAll { it >= index }
            starts.subList(index + 1, starts.size).clear()
            if (!forgettable) pages[index] = page
            starts += round.end()
            return page
        }

        /** One page being put together from [start] on. */
        private inner class Round(start: Place) {
            private val works = start.waiting.toMutableList()
            private val seen = start.seen.toMutableSet()
            private var batch = start.batch
            private var hasMore = start.hasMore
            private var failed = 0

            suspend fun fill() {
                // Only the first batch can fail the page: with something to show, the next one can wait.
                if (works.isEmpty() && hasMore) add(load(query, batch))
                if (!quick) return
                withTimeoutOrNull(MORE_BATCHES_LIMIT_MS) {
                    var left = MAX_BATCHES_PER_PAGE - 1
                    while (works.size < ENOUGH_FOR_A_PAGE && hasMore && left-- > 0) {
                        val next = guardedGallery { load(query, batch) } as? GalleryResult.Success ?: break
                        add(next.value)
                    }
                }
            }

            private fun add(found: ArtPage) {
                found.artworks.filterTo(works) { it.isSharpEnough && !it.isOfUndressedChildren && seen.add(it.key) }
                failed += found.failed
                hasMore = found.hasMore
                batch++
            }

            fun page(): ArtPage {
                val more = works.size > PAGE_SIZE || (hasMore && works.isNotEmpty())
                return ArtPage(works.take(PAGE_SIZE), hasMore = more, failed = failed)
            }

            fun end(): Place = Place(works.drop(PAGE_SIZE), seen, batch, hasMore)
        }
    }

    /** Where a page starts: the works that did not fit before it, the keys already used, and the next batch. */
    private class Place(
        val waiting: List<Artwork> = emptyList(),
        val seen: Set<String> = emptySet(),
        val batch: Int = 0,
        val hasMore: Boolean = true,
    )
}

/** The values of the last [size] keys used. */
internal class RecentMap<K, V>(private val size: Int) {
    private val entries = LinkedHashMap<K, V>()

    operator fun get(key: K): V? = entries.remove(key)?.also { entries[key] = it }

    operator fun set(key: K, value: V) {
        entries.remove(key)
        entries[key] = value
        if (entries.size > size) entries.remove(entries.keys.first())
    }
}
