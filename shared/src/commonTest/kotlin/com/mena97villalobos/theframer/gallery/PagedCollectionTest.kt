package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class PlainCollection(
    override val quick: Boolean = true,
    private val answer: suspend (query: String, batch: Int) -> ArtPage,
) : PagedCollection(ArtSource.Met) {
    val asked = mutableListOf<Pair<String, Int>>()

    override suspend fun load(query: String, batch: Int): ArtPage {
        asked += query to batch
        return answer(query, batch)
    }
}

private fun works(ids: IntRange) = ids.map { work(it) }

private fun ArtPage.ids(): List<Int> = artworks.map { it.id.toInt() }

class PagedCollectionTest {
    @Test
    fun oneLargeBatchIsShownTwentyAtATime() = runTest {
        val collection = PlainCollection { _, _ -> ArtPage(works(1..45), hasMore = false) }

        val pages = (0..3).map { collection.pageOf(page = it) }

        assertEquals(
            listOf((1..20).toList(), (21..40).toList(), (41..45).toList(), emptyList()),
            pages.map { it.ids() },
        )
        assertEquals(listOf(true, true, false, false), pages.map { it.hasMore })
        assertEquals(1, collection.asked.size)
    }

    @Test
    fun theNextPageAsksForTheNextBatch() = runTest {
        val collection = PlainCollection { _, batch ->
            ArtPage(works(batch * 20 + 1..batch * 20 + 20), hasMore = batch < 2)
        }

        assertEquals((1..20).toList(), collection.pageOf("sea").ids())
        assertEquals(listOf("sea" to 0), collection.asked)
        assertEquals((41..60).toList(), collection.pageOf("sea", page = 2).ids())
        assertFalse(collection.pageOf("sea", page = 2).hasMore)
        assertEquals(listOf("sea" to 0, "sea" to 1, "sea" to 2), collection.asked)
    }

    @Test
    fun aThinBatchIsFilledUpFromTheNextOnes() = runTest {
        val collection = PlainCollection { _, batch -> ArtPage(works(batch * 5 + 1..batch * 5 + 5), hasMore = true) }

        assertEquals((1..10).toList(), collection.pageOf().ids())
        assertEquals(2, collection.asked.size)
    }

    @Test
    fun aSearchWhoseFiltersLeaveNothingEndsAfterThreeBatches() = runTest {
        val collection = PlainCollection { _, _ -> ArtPage(emptyList(), hasMore = true) }

        val page = collection.pageOf("tiny pictures")

        assertEquals(MAX_BATCHES_PER_PAGE, collection.asked.size)
        assertEquals(ArtPage(emptyList(), hasMore = false), page)
    }

    @Test
    fun aSourceThatIsNotQuickIsAskedForOneBatchAPage() = runTest {
        val collection = PlainCollection(quick = false) { _, batch -> ArtPage(listOf(work(batch)), hasMore = true) }

        assertEquals(listOf(0), collection.pageOf().ids())
        assertEquals(1, collection.asked.size)
    }

    @Test
    fun aWorkIsNeverShownTwice() = runTest {
        val collection = PlainCollection { _, batch ->
            ArtPage(works(1..10) + works(10 * batch + 1..10 * batch + 20), hasMore = batch == 0)
        }

        assertEquals((1..20).toList(), collection.pageOf().ids())
        assertEquals((21..30).toList(), collection.pageOf(page = 1).ids())
    }

    @Test
    fun picturesTooSmallForTheTvAreLeftOut() = runTest {
        val pictures = listOf(
            work(1, width = 3400, height = 79),
            work(2, width = 798, height = 2916),
            work(3, width = 1280, height = 720),
            work(4, width = 0, height = 0),
            work(5, width = 5000, height = 700),
        )
        val collection = PlainCollection { _, _ -> ArtPage(pictures, hasMore = false) }

        assertEquals(listOf(3, 4), collection.pageOf().ids())
    }

    @Test
    fun aPageAskedForAgainComesFromMemory() = runTest {
        val collection = PlainCollection { _, _ -> ArtPage(works(1..45), hasMore = false) }

        val first = collection.pageOf("monet")
        collection.pageOf("van gogh")

        assertEquals(first, collection.pageOf(" monet "))
        assertEquals(listOf("monet" to 0, "van gogh" to 0), collection.asked)
    }

    @Test
    fun onlyTheLastSearchesAreRemembered() = runTest {
        val collection = PlainCollection { _, _ -> ArtPage(works(1..20), hasMore = false) }
        (1..REMEMBERED_SEARCHES).forEach { collection.pageOf("word $it") }
        collection.pageOf("word 1")
        collection.pageOf("one more")
        collection.asked.clear()

        collection.pageOf("word 1")
        collection.pageOf("word 2")

        assertEquals(listOf("word 2" to 0), collection.asked)
    }

    @Test
    fun aFailureIsNotRemembered() = runTest {
        var calls = 0
        val collection = PlainCollection { _, _ ->
            if (++calls == 1) throw GalleryFailure(GalleryError.Busy)
            ArtPage(works(1..20), hasMore = false)
        }

        assertEquals(GalleryError.Busy, collection.failure("sea"))
        assertEquals(20, collection.works("sea").size)
    }

    @Test
    fun anEmptyFeaturedSetIsAskedForAgainButNothingFoundIsAnAnswer() = runTest {
        val collection = PlainCollection { _, _ -> ArtPage(emptyList(), hasMore = false) }

        repeat(2) { collection.pageOf("") }
        repeat(2) { collection.pageOf("zzqxjv") }

        assertEquals(listOf("" to 0, "" to 0, "zzqxjv" to 0), collection.asked)
    }

    @Test
    fun aPageWithWorksMissingIsAskedForAgain() = runTest {
        var calls = 0
        val collection = PlainCollection(quick = false) { _, _ ->
            calls++
            if (calls == 1) {
                ArtPage(works(1..9), hasMore = true, failed = 3)
            } else {
                ArtPage(works(1..12), hasMore = true)
            }
        }

        assertEquals(3, collection.pageOf("sea").failed)
        assertEquals(ArtPage(works(1..12), hasMore = true), collection.pageOf("sea"))
        assertEquals(listOf("sea" to 0, "sea" to 0), collection.asked)
    }

    @Test
    fun aSecondBatchThatFailsDoesNotTakeTheFirstWithIt() = runTest {
        val collection = PlainCollection { _, batch ->
            if (batch == 1) throw GalleryFailure(GalleryError.Server)
            ArtPage(works(1..3), hasMore = true)
        }

        val page = collection.pageOf()

        assertEquals(listOf(1, 2, 3), page.ids())
        assertTrue(page.hasMore)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aSlowSecondBatchDoesNotHoldThePageBack() = runTest {
        val collection = PlainCollection { _, batch ->
            delay(if (batch == 0) 1_000 else 60_000)
            ArtPage(works(1..3), hasMore = true)
        }

        assertEquals(listOf(1, 2, 3), collection.pageOf().ids())
        assertEquals(5_000, currentTime)
    }

    @Test
    fun wideWorksGoFirstAndKeepTheirOrder() {
        val mixed = listOf(
            work(1, width = 2000, height = 3000),
            work(2, width = 3000, height = 2000),
            work(3, width = 0, height = 0),
            work(4, width = 2399, height = 2000),
            work(5, width = 2400, height = 2000),
        )

        assertEquals(listOf("2", "5", "1", "3", "4"), mixed.wideFirst().map { it.id })
    }
}
