package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.gallery.ArtSource.Chicago
import com.mena97villalobos.theframer.gallery.ArtSource.Cleveland
import com.mena97villalobos.theframer.gallery.ArtSource.Fng
import com.mena97villalobos.theframer.gallery.ArtSource.Met
import com.mena97villalobos.theframer.gallery.ArtSource.Mia
import com.mena97villalobos.theframer.gallery.ArtSource.Nga
import com.mena97villalobos.theframer.gallery.ArtSource.Rijksmuseum
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val featured = FeedRequest(GalleryKind.Paintings)
private val monet = FeedRequest(GalleryKind.Paintings, query = "monet")

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryFeedTest {
    private fun TestScope.feedOf(vararg collections: FakeCollection, request: FeedRequest = featured) =
        GalleryFeed(request, collections.toList(), scope = this)

    private val GalleryFeed.ids get() = state.value.artworks.map { it.id }

    /** Lets [ms] pass, with everything that is due at the end of it. */
    private fun TestScope.wait(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun ids(source: ArtSource, numbers: IntRange) = numbers.map { "$source$it" }

    @Test
    fun aSlowSourceJoinsAtTheEndAndMovesNothing() = runTest {
        val fast = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..20)), takes = 100)
        val slow = FakeCollection(Cleveland, listOf(pageOf(Cleveland, 1..20)), takes = 3_000)
        val feed = feedOf(slow, fast)
        assertEquals(setOf(Cleveland, Chicago), feed.state.value.asking)
        feed.start()
        wait(100)
        assertEquals(ids(Chicago, 1..3), feed.ids)
        assertEquals(setOf(Cleveland), feed.state.value.asking)
        wait(3_000)
        assertEquals(ids(Chicago, 1..3) + ids(Cleveland, 1..3), feed.ids)
        assertTrue(feed.state.value.asking.isEmpty())
    }

    @Test
    fun theFirstScreenShowsMoreThanOneSource() = runTest {
        val sources = listOf(Nga, Fng, Chicago, Cleveland).map { FakeCollection(it, listOf(pageOf(it, 1..20))) }
        val feed = feedOf(*sources.toTypedArray())
        feed.start()
        advanceUntilIdle()
        assertEquals(setOf(Nga, Fng), feed.state.value.artworks.take(6).map { it.source }.toSet())
        assertEquals(4, feed.state.value.artworks.map { it.source }.toSet().size)
    }

    @Test
    fun noSourceShowsItsSecondHandfulWhileAQuickOneIsStillAsked() = runTest {
        val fast = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..20)), takes = 100)
        val slow = FakeCollection(Cleveland, listOf(pageOf(Cleveland, 1..20)), takes = 3_000)
        val feed = feedOf(fast, slow)
        feed.start()
        wait(2_000)
        assertFalse(feed.state.value.hasMore)
        wait(1_000)
        assertTrue(feed.state.value.hasMore)
        feed.more()
        runCurrent()
        val first = ids(Chicago, 1..3) + ids(Cleveland, 1..3)
        assertEquals(first + ids(Chicago, 4..9) + ids(Cleveland, 4..9), feed.ids)
        advanceUntilIdle()
    }

    @Test
    fun aSourceThatHangsHoldsTheOthersBackOnlyForAMoment() = runTest {
        val fast = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..20)), takes = 100)
        val hanging = FakeCollection(Cleveland, listOf(pageOf(Cleveland, 1..20)), takes = 60_000)
        val feed = feedOf(fast, hanging)
        feed.start()
        wait(PATIENCE_MS)
        assertTrue(feed.state.value.hasMore)
        feed.more()
        wait(SOURCE_LIMIT_MS)
        assertEquals(ids(Chicago, 1..9), feed.ids)
        assertEquals(mapOf(Cleveland to GalleryError.Timeout), feed.state.value.failed)
        assertFalse(feed.state.value.allFailed)
        assertEquals(0, hanging.running)
    }

    @Test
    fun aSourceKnownToBeSlowIsWaitedForLonger() = runTest {
        val slow = FakeCollection(Cleveland, listOf(pageOf(Cleveland, 1..2)), takes = 40_000, limitMillis = 45_000)
        val feed = feedOf(slow)
        feed.start()
        wait(SOURCE_LIMIT_MS + 1_000)
        assertEquals(setOf(Cleveland), feed.state.value.asking)
        advanceUntilIdle()
        assertEquals(ids(Cleveland, 1..2), feed.ids)
        assertTrue(feed.state.value.failed.isEmpty())
    }

    @Test
    fun tryingAgainAsksOnlyTheSourceThatFailed() = runTest {
        val good = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..3)))
        val bad = FakeCollection(Cleveland, emptyList())
        bad.answer = { GalleryResult.Failure(GalleryError.Server) }
        val feed = feedOf(good, bad)
        feed.start()
        advanceUntilIdle()
        assertEquals(mapOf(Cleveland to GalleryError.Server), feed.state.value.failed)
        assertTrue(feed.state.value.isComplete, "What failed is said on its own line.")

        bad.answer = { pageOf(Cleveland, 1..2) }
        feed.retry()
        runCurrent()
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..3) + ids(Cleveland, 1..2), feed.ids)
        assertTrue(feed.state.value.failed.isEmpty())
        assertEquals(listOf(0), good.asked)
        assertEquals(listOf(0, 0), bad.asked)
    }

    @Test
    fun tryingAgainForMissingWorksAddsOnlyTheOnesThatAreNew() = runTest {
        val source = FakeCollection(Met, listOf(pageOf(Met, 1..3, failed = 2)))
        val other = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..1)))
        val feed = feedOf(source, other)
        feed.start()
        advanceUntilIdle()
        assertEquals(2, feed.state.value.missing)

        source.answer = { pageOf(Met, 1..5) }
        feed.retry()
        advanceUntilIdle()
        assertEquals(0, feed.state.value.missing)
        assertEquals(ids(Met, 1..3) + ids(Chicago, 1..1) + ids(Met, 4..5), feed.ids)
        assertEquals(listOf(0), other.asked)
    }

    @Test
    fun missingWorksStayMissingWhenTryingAgainFails() = runTest {
        val source = FakeCollection(Met, listOf(pageOf(Met, 1..3, failed = 2)))
        val feed = feedOf(source)
        feed.start()
        advanceUntilIdle()
        source.answer = { GalleryResult.Failure(GalleryError.Busy) }
        feed.retry()
        advanceUntilIdle()
        assertEquals(2, feed.state.value.missing)
        assertTrue(feed.state.value.failed.isEmpty())
    }

    @Test
    fun aWorkThatComesTwiceIsShownOnce() = runTest {
        val source = FakeCollection(Chicago, emptyList())
        source.answer = { page ->
            val found = works(Chicago, if (page == 0) 1..4 else 3..6)
            GalleryResult.Success(ArtPage(found + found, hasMore = page == 0))
        }
        val feed = feedOf(source)
        feed.start()
        advanceUntilIdle()
        feed.more()
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..6), feed.ids)
    }

    @Test
    fun oneSourceAloneShowsWholePagesUntilTheLast() = runTest {
        val pages = listOf(pageOf(Chicago, 1..20, hasMore = true), pageOf(Chicago, 21..30))
        val source = FakeCollection(Chicago, pages, takes = 100)
        val feed = feedOf(source, request = monet.copy(source = Chicago))
        feed.start()
        advanceUntilIdle()
        assertEquals(20, feed.ids.size)
        assertTrue(feed.state.value.hasMore)
        assertFalse(feed.state.value.isComplete)
        feed.more()
        runCurrent()
        assertTrue(feed.state.value.loadingMore)
        assertTrue(feed.state.value.asking.isEmpty())
        assertFalse(feed.state.value.isComplete)
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..30), feed.ids)
        assertFalse(feed.state.value.hasMore)
        assertTrue(feed.state.value.isComplete)
    }

    @Test
    fun aSourceThatRepeatsItselfIsNotAskedForEver() = runTest {
        val source = FakeCollection(Chicago, emptyList())
        source.answer = { pageOf(Chicago, 1..5, hasMore = true) }
        val feed = feedOf(source)
        feed.start()
        advanceUntilIdle()
        feed.more()
        advanceUntilIdle()
        assertFalse(feed.state.value.hasMore)
        feed.more()
        advanceUntilIdle()
        assertEquals(listOf(0, 1), source.asked)
    }

    @Test
    fun aFailedNextPageKeepsWhatIsThereAndIsAskedAgainOnlyByTheUser() = runTest {
        val source = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..3, hasMore = true)))
        val feed = feedOf(source)
        feed.start()
        advanceUntilIdle()
        source.answer = { GalleryResult.Failure(GalleryError.Network) }
        feed.more()
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..3), feed.ids)
        assertEquals(mapOf(Chicago to GalleryError.Network), feed.state.value.failed)
        assertFalse(feed.state.value.hasMore)
        assertFalse(feed.state.value.allFailed)

        source.answer = { page -> pageOf(Chicago, 4..page + 5) }
        feed.retry()
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..6), feed.ids)
    }

    @Test
    fun sourcesThatNeedManyRequestsWaitForTheQuickOnesAndGoTwoAtATime() = runTest {
        val quick = listOf(Chicago, Cleveland, Mia, Nga, Fng)
            .map { FakeCollection(it, listOf(pageOf(it, 1..1)), takes = 1_000) }
        val heavy = listOf(Met, Rijksmuseum, ArtSource.Smithsonian)
            .map { FakeCollection(it, listOf(pageOf(it, 1..1)), takes = 1_000, quick = false) }
        val feed = feedOf(*heavy.toTypedArray(), *quick.toTypedArray())
        feed.start()
        runCurrent()
        assertEquals(4, quick.sumOf { it.running })
        assertEquals(0, heavy.sumOf { it.running })
        wait(1_000)
        assertEquals(1, quick.sumOf { it.running })
        assertEquals(0, heavy.sumOf { it.running })
        wait(1_000)
        assertEquals(2, heavy.sumOf { it.running })
        advanceUntilIdle()
        assertEquals(8, feed.ids.size)
    }

    @Test
    fun aQuickSourceThatHangsDoesNotStopTheOnesThatWait() = runTest {
        val hanging = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..1)), takes = 60_000)
        val heavy = FakeCollection(Met, listOf(pageOf(Met, 1..1)), takes = 500, quick = false)
        val feed = feedOf(hanging, heavy)
        feed.start()
        wait(PATIENCE_MS + 500)
        assertEquals(ids(Met, 1..1), feed.ids)
        advanceUntilIdle()
    }

    @Test
    fun aStoppedListTakesNothingInAndGoesOnWhereItWas() = runTest {
        val fast = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..3)), takes = 100)
        val slow = FakeCollection(Cleveland, listOf(pageOf(Cleveland, 1..3)), takes = 1_000)
        val feed = feedOf(fast, slow)
        feed.start()
        wait(500)
        feed.stop()
        runCurrent()
        assertEquals(0, slow.running)
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..3), feed.ids)
        assertEquals(setOf(Cleveland), feed.state.value.asking)

        feed.start()
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..3) + ids(Cleveland, 1..3), feed.ids)
        assertEquals(listOf(0), fast.asked)
        assertEquals(listOf(0, 0), slow.asked)
    }

    @Test
    fun aListThatGoesOnDoesNotHoldBackForASourceThatHangs() = runTest {
        val fast = FakeCollection(Chicago, listOf(pageOf(Chicago, 1..20)), takes = 100)
        val hanging = FakeCollection(Cleveland, listOf(pageOf(Cleveland, 1..20)), takes = 60_000)
        val feed = feedOf(fast, hanging)
        feed.start()
        wait(500)
        feed.stop()
        runCurrent()
        feed.start()
        wait(PATIENCE_MS)
        assertEquals(setOf(Cleveland), feed.state.value.asking)
        assertTrue(feed.state.value.hasMore)
        advanceUntilIdle()
    }

    @Test
    fun nothingFeaturedIsNoAnswerButNothingFoundIsOne() = runTest {
        val empty = pageOf(Chicago, IntRange.EMPTY)
        val opening = feedOf(FakeCollection(Chicago, listOf(empty)))
        opening.start()
        advanceUntilIdle()
        assertTrue(opening.state.value.allFailed)

        val search = feedOf(FakeCollection(Chicago, listOf(empty)), request = monet)
        search.start()
        advanceUntilIdle()
        assertFalse(search.state.value.allFailed)
        assertTrue(search.state.value.failed.isEmpty())
    }

    @Test
    fun worksThatAllFailedToLoadAreNotNothingFound() = runTest {
        val feed = feedOf(FakeCollection(Met, listOf(pageOf(Met, IntRange.EMPTY, failed = 20))), request = monet)
        feed.start()
        advanceUntilIdle()
        assertTrue(feed.state.value.allFailed)
        assertEquals(0, feed.state.value.missing)
    }

    @Test
    fun openingAListWithNothingToShowAsksAgain() = runTest {
        val source = FakeCollection(Chicago, emptyList())
        source.answer = { GalleryResult.Failure(GalleryError.Network) }
        val feed = feedOf(source)
        feed.start()
        advanceUntilIdle()
        source.answer = { pageOf(Chicago, 1..2) }
        feed.start()
        advanceUntilIdle()
        assertEquals(ids(Chicago, 1..2), feed.ids)
    }
}
