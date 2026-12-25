package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private fun painting(id: String, title: String, artist: String) =
    work(id, source = ArtSource.Nga).copy(title = title, artist = artist)

private val sample = listOf(
    painting("1", "The Bridge at Argenteuil", "Claude Monet"),
    painting("2", "The Fortress of Königstein", "Bernardo Bellotto"),
    painting("3", "Château Noir", "Paul Cezanne"),
    painting("4", "Green Wheat Fields, Auvers", "Vincent van Gogh"),
)

class NgaCollectionTest {
    private val collection = NgaCollection(sample)

    private suspend fun found(query: String): List<String> = collection.works(query).map { it.id }

    @Test
    fun featuredIsTheWholeList() = runTest {
        assertEquals(sample, collection.works())
        assertEquals(sample, collection.works("   "))
    }

    @Test
    fun searchesByTitleOrArtistIgnoringCase() = runTest {
        assertEquals(listOf("4"), found("wheat FIELDS"))
        assertEquals(listOf("1"), found("monet"))
        assertEquals(listOf("4"), found("van gogh wheat"))
        assertEquals(emptyList(), found("Rothko"))
        assertEquals(emptyList(), found("?!"))
    }

    @Test
    fun searchIgnoresAccentsInTheQueryAndTheTitle() = runTest {
        assertEquals(listOf("2"), found("konigstein"))
        assertEquals(listOf("3"), found("Château"))
        assertEquals(listOf("3"), found("chateau noir"))
        assertEquals(listOf("3"), found("Cézanne"))
    }

    @Test
    fun theDefaultCollectionSearchesTheCuratedList() = runTest {
        assertEquals(listOf("74796"), NgaCollection().works("japanese footbridge").map { it.id })
    }
}
