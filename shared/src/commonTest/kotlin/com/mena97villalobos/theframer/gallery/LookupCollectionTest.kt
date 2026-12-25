package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Finds [found] for every search, and answers each lookup as [answer] says: the work's number and how often so far. */
private class NumberedCollection(
    private val found: IntRange,
    featured: List<Artwork> = emptyList(),
    private val searchTime: Long = 0,
    private val answer: suspend (number: Int, attempt: Int) -> Artwork?,
) : LookupCollection<Int>(ArtSource.Met, featured) {
    val lookups = mutableListOf<Int>()
    var searches = 0

    override suspend fun search(query: String, batch: Int): Keys<Int> {
        searches++
        delay(searchTime)
        return Keys(found.toList(), hasMore = false)
    }

    override suspend fun fetch(key: Int): Artwork? {
        lookups += key
        return answer(key, lookups.count { it == key })
    }
}

private fun ArtPage.ids(): List<Int> = artworks.map { it.id.toInt() }

private fun fail(error: GalleryError): Nothing = throw GalleryFailure(error)

@OptIn(ExperimentalCoroutinesApi::class)
class LookupCollectionTest {
    @Test
    fun aPageLooksUpTwelveWorksAndKeepsTheirOrder() = runTest {
        val collection = NumberedCollection(1..30) { number, _ ->
            delay(100L - number)
            work(number)
        }

        val page = collection.pageOf("sea")

        assertEquals((1..12).toList(), page.ids())
        assertTrue(page.hasMore)
        assertEquals(12, collection.lookups.size)
    }

    @Test
    fun theKeysLeftOverServeTheNextPages() = runTest {
        val collection = NumberedCollection(1..30) { number, _ -> work(number) }

        assertEquals((13..24).toList(), collection.pageOf("sea", page = 1).ids())
        assertEquals((25..30).toList(), collection.pageOf("sea", page = 2).ids())
        assertEquals(false, collection.pageOf("sea", page = 2).hasMore)
        assertEquals(1, collection.searches)
    }

    @Test
    fun worksThatMayNotBeUsedAreLeftOutAndNotCountedAsFailed() = runTest {
        val collection = NumberedCollection(1..4) { number, _ -> work(number).takeIf { number != 2 } }

        assertEquals(ArtPage(listOf(work(1), work(3), work(4)), hasMore = false), collection.pageOf("sea"))
    }

    @Test
    fun aFailedLookupIsTriedOnceMore() = runTest {
        val collection = NumberedCollection(1..3) { number, attempt ->
            if (number == 2 && attempt == 1) fail(GalleryError.Network) else work(number)
        }

        val page = collection.pageOf("sea")

        assertEquals(listOf(1, 2, 3), page.ids())
        assertEquals(0, page.failed)
    }

    @Test
    fun theWorksThatDidNotArriveAreCounted() = runTest {
        val collection = NumberedCollection(1..10) { number, _ ->
            if (number in 3..5) fail(GalleryError.Server) else work(number)
        }

        val page = collection.pageOf("sea")

        assertEquals(7, page.artworks.size)
        assertEquals(3, page.failed)
    }

    @Test
    fun askingAgainOnlyLooksUpWhatIsMissing() = runTest {
        val collection = NumberedCollection(1..5) { number, attempt ->
            if (number == 4 && attempt <= 2) fail(GalleryError.Server) else work(number)
        }
        assertEquals(1, collection.pageOf("sea").failed)
        collection.lookups.clear()

        // The third attempt at number 4, which the source now answers.
        collection.lookups += listOf(4, 4)
        assertEquals(listOf(1, 2, 3, 4, 5), collection.pageOf("sea").ids())
        assertEquals(listOf(4, 4, 4), collection.lookups)
    }

    @Test
    fun aRefusalSendsNoFurtherLookups() = runTest {
        val collection = NumberedCollection(1..12) { _, _ ->
            delay(10)
            fail(GalleryError.Busy)
        }

        assertEquals(GalleryError.Busy, collection.failure("sea"))
        assertEquals(LOOKUPS_AT_ONCE, collection.lookups.size)
    }

    @Test
    fun aRefusalHalfwayKeepsWhatArrived() = runTest {
        val collection = NumberedCollection(1..12) { number, _ ->
            delay(10)
            if (number > 4) fail(GalleryError.Busy) else work(number)
        }

        val page = collection.pageOf("sea")

        assertEquals(listOf(1, 2, 3, 4), page.ids())
        assertEquals(8, page.failed)
    }

    @Test
    fun recordsThatCannotBeReadAreAFailureOnlyWhenTheyAreAllThereIs() = runTest {
        val allBroken = NumberedCollection(1..3) { _, _ -> throw SerializationException("odd") }
        val someGone = NumberedCollection(1..3) { number, _ ->
            if (number == 1) null else throw SerializationException("odd")
        }

        assertEquals(GalleryError.Malformed, allBroken.failure("sea"))
        assertEquals(ArtPage(emptyList(), hasMore = false, failed = 2), someGone.pageOf("sea"))
    }

    @Test
    fun aPageShowsWhatArrivedInTime() = runTest {
        val collection = NumberedCollection(1..12) { number, _ ->
            delay(10_000)
            work(number)
        }

        val page = collection.pageOf("sea")

        assertEquals(LOOKUP_PAGE_LIMIT_MS, currentTime)
        assertEquals(listOf(1, 2, 3, 4), page.ids())
        assertEquals(8, page.failed)
    }

    @Test
    fun aSearchThatTakesTooLongIsATimeout() = runTest {
        val collection = NumberedCollection(1..12, searchTime = 60_000) { number, _ -> work(number) }

        assertEquals(GalleryError.Timeout, collection.failure("sea"))
        assertEquals(LOOKUP_PAGE_LIMIT_MS, currentTime)
    }

    @Test
    fun noMoreThanFourLookupsRunAtOnce() = runTest {
        var running = 0
        var most = 0
        val collection = NumberedCollection(1..12) { number, _ ->
            most = maxOf(most, ++running)
            delay(20)
            running--
            work(number)
        }

        assertEquals(12, collection.works("sea").size)
        assertEquals(LOOKUPS_AT_ONCE, most)
    }

    @Test
    fun aWorkIsLookedUpOnceHoweverManySearchesFindIt() = runTest {
        val collection = NumberedCollection(1..3) { number, _ -> work(number) }

        collection.pageOf("sea")
        collection.pageOf("ships")

        assertEquals(listOf(1, 2, 3), collection.lookups)
    }

    @Test
    fun aSearchThatFindsAFeaturedWorkShowsTheAppsOwnRecord() = runTest {
        val featured = work(2, width = 3840, height = 2160)
        val collection = NumberedCollection(1..3, listOf(featured)) { number, _ -> work(number, width = 0, height = 0) }

        val works = collection.works("sea")

        assertEquals(featured, works[1])
        assertEquals(listOf(1, 3), collection.lookups)
    }

    @Test
    fun aFeaturedSetThatComesWithTheAppAsksForNothing() = runTest {
        val featured = (1..42).map { work(it) }
        val collection = NumberedCollection(100..110, featured) { number, _ -> work(number) }

        val pages = (0..2).map { collection.pageOf(page = it) }

        assertEquals(featured, pages.flatMap { it.artworks })
        assertEquals(listOf(20, 20, 2), pages.map { it.artworks.size })
        assertEquals(0, collection.searches)
        assertEquals(false, collection.quick)
    }
}
