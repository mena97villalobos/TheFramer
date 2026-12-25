package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private val sea = (1..9).joinToString(",") { """["own$it","Sea $it"]""" }
private val list = """{"fields":["id","title"],"featured":["own2"],"items":[$sea,["house","House"]]}"""

class BundledCollectionTest {
    private val asked = mutableListOf<Pair<String, Int>>()

    /** On the caller's thread, for the reason [FakeSource] gives. */
    private val works = BundledWorks({ work(it["id"], source = ArtSource.Eso) }, Dispatchers.Unconfined) { list }

    private fun ids(page: ArtPage): List<String> = page.artworks.map { it.id }

    /** A live search with one work a page that is new and one the app has itself, and a second and last page. */
    private suspend fun search(query: String, batch: Int): ArtPage {
        asked += query to batch
        val found = listOf(work("own1", source = ArtSource.Eso), work("live$batch", source = ArtSource.Eso))
        return ArtPage(found, hasMore = batch < 1)
    }

    @Test
    fun withoutASearchTheListIsAllThereIs() = runTest {
        val collection = BundledCollection(ArtSource.Eso, works)

        assertEquals(listOf("own2"), ids(collection.pageOf()))
        assertEquals(ArtPage(emptyList(), hasMore = false), collection.pageOf("mountain"))
        assertEquals(false, collection.pageOf("house").hasMore)
    }

    @Test
    fun theFeaturedWorksNeverAskTheSource() = runTest {
        val page = BundledCollection(ArtSource.Eso, works, ::search).pageOf()

        assertEquals(listOf("own2"), ids(page))
        assertEquals(false, page.hasMore)
        assertEquals(emptyList(), asked)
    }

    @Test
    fun theAppsOwnMatchesComeFirstAndDoNotWait() = runTest {
        val collection = BundledCollection(ArtSource.Eso, works, ::search)

        val first = collection.pageOf("sea")
        assertEquals((1..9).map { "own$it" }, ids(first))
        assertEquals(true, first.hasMore)
        assertEquals(emptyList(), asked)

        // The one the app has itself is not shown twice.
        assertEquals(listOf("live0", "live1"), ids(collection.pageOf("sea", page = 1)))
        assertEquals(listOf("sea" to 0, "sea" to 1), asked)
    }

    @Test
    fun aSlowSourceIsAskedOnceForTheTopUpAndTheNextPage() = runTest {
        val answered = CompletableDeferred<Unit>()
        val source = FakeSource {
            answered.await()
            json("[]")
        }
        val archive = AstronomyArchive.eso(source.http)
        val collection = BundledCollection(ArtSource.Eso, works, archive::search)

        // One work of its own is few, so the page waits a moment for the archive, which is not that quick.
        val first = collection.pageOf("house")
        assertEquals(listOf("house"), ids(first))
        assertEquals(true, first.hasMore)

        answered.complete(Unit)
        assertEquals(ArtPage(emptyList(), hasMore = false), collection.pageOf("house", page = 1))
        assertEquals(1, source.requests.size)
    }

    @Test
    fun withNothingOfItsOwnTheFirstPageIsTheSourcesFirst() = runTest {
        val first = BundledCollection(ArtSource.Eso, works, ::search).pageOf("volcano")

        assertEquals(listOf("own1", "live0", "live1"), ids(first))
        assertEquals("volcano" to 0, asked.first())
    }
}
