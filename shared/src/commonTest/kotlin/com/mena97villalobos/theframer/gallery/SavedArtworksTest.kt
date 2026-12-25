package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.TextStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class MemoryStore(var text: String? = null) : TextStore {
    override suspend fun read(): String? = text

    override suspend fun write(text: String) {
        this.text = text
    }
}

private fun artwork(id: String, source: ArtSource = ArtSource.Met) = Artwork(
    source = source,
    id = id,
    title = "Work $id",
    artist = "Artist",
    date = "1889",
    medium = "Oil on canvas",
    dimensions = "",
    imageUrl = "https://example.test/$id.jpg",
    thumbnailUrl = "https://example.test/$id-small.jpg",
    objectUrl = "https://example.test/$id",
    width = 4000,
    height = 2500,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SavedArtworksTest {
    private fun TestScope.savedIn(store: MemoryStore) = SavedArtworks(store, scope = this)

    @Test
    fun savesNewestFirstAndKeepsThemForTheNextLaunch() = runTest {
        val store = MemoryStore()
        val saved = savedIn(store)
        saved.toggle(artwork("1"))
        saved.toggle(artwork("2"))
        advanceUntilIdle()
        assertEquals(listOf("2", "1"), saved.saved.value.map { it.id })

        val nextLaunch = savedIn(store)
        advanceUntilIdle()
        assertEquals(saved.saved.value, nextLaunch.saved.value)
    }

    @Test
    fun togglingAgainRemovesItAlsoFromTheStore() = runTest {
        val store = MemoryStore()
        val saved = savedIn(store)
        saved.toggle(artwork("1"))
        saved.toggle(artwork("1"))
        advanceUntilIdle()
        assertTrue(saved.saved.value.isEmpty())
        assertEquals("[]", store.text)
    }

    @Test
    fun sameIdFromAnotherSourceIsAnotherArtwork() = runTest {
        val saved = savedIn(MemoryStore())
        saved.toggle(artwork("1", ArtSource.Met))
        saved.toggle(artwork("1", ArtSource.Chicago))
        advanceUntilIdle()
        assertEquals(2, saved.saved.value.size)
    }

    @Test
    fun aSaveBeforeTheFirstReadDoesNotLoseWhatWasStored() = runTest {
        val store = MemoryStore(encodeArtworks(listOf(artwork("old"))))
        val saved = savedIn(store)
        saved.toggle(artwork("new"))
        advanceUntilIdle()
        assertEquals(listOf("new", "old"), saved.saved.value.map { it.id })
    }

    @Test
    fun leavesOutEntriesThisVersionCannotRead() {
        val known = encodeArtworks(listOf(artwork("1")))
        val unknownSource = known.removeSurrounding("[", "]").replace("\"Met\"", "\"GoneMuseum\"")
        val read = decodeArtworks("[$unknownSource,${known.removeSurrounding("[", "]")},{}]")
        assertEquals(listOf("1"), read.map { it.id })
    }

    @Test
    fun aBrokenFileCountsAsEmpty() {
        assertTrue(decodeArtworks("not json").isEmpty())
        assertTrue(decodeArtworks("{}").isEmpty())
    }
}
