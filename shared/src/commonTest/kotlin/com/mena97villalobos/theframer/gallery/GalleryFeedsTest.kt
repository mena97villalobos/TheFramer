package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryFeedsTest {
    private val source = FakeCollection(ArtSource.Chicago, listOf(pageOf(ArtSource.Chicago, 1..3)), takes = 100)

    private fun TestScope.feeds() = GalleryFeeds(scope = this) { listOf(source) }

    private fun search(query: String) = FeedRequest(GalleryKind.Paintings, query = query)

    @Test
    fun comingBackShowsTheSameListAndAsksNobody() = runTest {
        val feeds = feeds()
        feeds.show(feeds.feed(search("monet")))
        advanceUntilIdle()
        feeds.show(feeds.feed(search("sea")))
        advanceUntilIdle()
        val again = feeds.feed(search("monet"))
        assertEquals(3, again.state.value.artworks.size)
        feeds.show(again)
        advanceUntilIdle()
        assertEquals(2, source.asked.size)
    }

    @Test
    fun anotherSearchStopsTheOneBefore() = runTest {
        val feeds = feeds()
        feeds.show(feeds.feed(search("mon")))
        runCurrent()
        assertEquals(1, source.running)
        feeds.show(feeds.feed(search("monet")))
        runCurrent()
        assertEquals(1, source.running)
        advanceUntilIdle()
        assertEquals(0, feeds.feed(search("mon")).state.value.artworks.size)
        assertEquals(3, feeds.feed(search("monet")).state.value.artworks.size)
    }

    @Test
    fun theListUsedLongestAgoIsForgottenFirst() = runTest {
        val feeds = feeds()
        val first = feeds.feed(search("0"))
        feeds.show(first)
        repeat(KEPT_FEEDS - 1) { feeds.show(feeds.feed(search("${it + 1}"))) }
        feeds.show(first)
        val second = feeds.feed(search("1"))
        feeds.show(feeds.feed(search("one more")))
        assertSame(first, feeds.feed(search("0")))
        assertNotSame(second, feeds.feed(search("1")))
    }
}
