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

private fun artwork(id: String, source: ArtSource = ArtSource.Met) = testArtwork(id, source)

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
    fun undoingARemovalPutsTheWorkBackInItsPlace() = runTest {
        val store = MemoryStore(encodeArtworks(listOf(artwork("3"), artwork("2"), artwork("1"))))
        val saved = savedIn(store)
        saved.toggle(artwork("2"))
        saved.restore(artwork("2"), place = 1)
        advanceUntilIdle()
        assertEquals(listOf("3", "2", "1"), saved.saved.value.map { it.id })
        assertEquals(saved.saved.value, decodeArtworks(store.text.orEmpty()))
    }

    @Test
    fun undoingTooLateDoesNotSaveTheWorkTwice() = runTest {
        val saved = savedIn(MemoryStore(encodeArtworks(listOf(artwork("2"), artwork("1")))))
        saved.toggle(artwork("1"))
        saved.toggle(artwork("1"))
        saved.restore(artwork("1"), place = 1)
        advanceUntilIdle()
        assertEquals(listOf("1", "2"), saved.saved.value.map { it.id })
    }

    @Test
    fun saysWhenAnEmptyListMeansNothingIsSaved() = runTest {
        val saved = savedIn(MemoryStore())
        assertEquals(false, saved.isLoaded.value)
        advanceUntilIdle()
        assertEquals(true, saved.isLoaded.value)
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
