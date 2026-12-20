package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun painting(id: String, title: String, artist: String = "Artist $id") = Artwork(
    source = ArtSource.Nga,
    id = id,
    title = title,
    artist = artist,
    date = "1874",
    medium = "Oil on canvas",
    dimensions = "60 x 79.7 cm",
    imageUrl = "https://api.nga.gov/iiif/$id/full/!3840,3840/0/default.jpg",
    thumbnailUrl = "https://api.nga.gov/iiif/$id/full/!400,400/0/default.jpg",
    objectUrl = "https://www.nga.gov/artworks/$id-painting",
)

private val sample = listOf(
    painting("1", "The Bridge at Argenteuil", "Claude Monet"),
    painting("2", "The Fortress of Königstein", "Bernardo Bellotto"),
    painting("3", "Château Noir", "Paul Cezanne"),
    painting("4", "Green Wheat Fields, Auvers", "Vincent van Gogh"),
)

private suspend fun NgaCollection.found(query: String): List<Artwork> =
    assertIs<GalleryResult.Success<List<Artwork>>>(search(query)).value

class NgaCollectionTest {
    private val collection = NgaCollection(sample)

    @Test
    fun theSourceIsTheNga() {
        assertEquals(ArtSource.Nga, collection.source)
    }

    @Test
    fun featuredIsTheWholeList() = runTest {
        assertEquals(sample, assertIs<GalleryResult.Success<List<Artwork>>>(collection.featured()).value)
    }

    @Test
    fun searchesByTitleIgnoringCase() = runTest {
        assertEquals(listOf("4"), collection.found("wheat FIELDS").map { it.id })
    }

    @Test
    fun searchesByArtist() = runTest {
        assertEquals(listOf("1"), collection.found("monet").map { it.id })
    }

    @Test
    fun searchIgnoresAccentsInTheQueryAndTheTitle() = runTest {
        assertEquals(listOf("2"), collection.found("konigstein").map { it.id })
        assertEquals(listOf("3"), collection.found("Château").map { it.id })
        assertEquals(listOf("3"), collection.found("chateau noir").map { it.id })
        assertEquals(listOf("3"), collection.found("Cézanne").map { it.id })
    }

    @Test
    fun aBlankQueryFindsNothing() = runTest {
        assertTrue(collection.found("").isEmpty())
        assertTrue(collection.found("   ").isEmpty())
    }

    @Test
    fun anUnknownQueryFindsNothing() = runTest {
        assertTrue(collection.found("Rothko").isEmpty())
    }

    @Test
    fun searchStopsAtTheLimit() = runTest {
        val many = (1..GALLERY_SEARCH_LIMIT + 5).map { painting("$it", "Seascape $it") }

        val found = NgaCollection(many).found("seascape")

        assertEquals(GALLERY_SEARCH_LIMIT, found.size)
        assertEquals(many.take(GALLERY_SEARCH_LIMIT), found)
    }

    @Test
    fun theDefaultCollectionSearchesTheCuratedList() = runTest {
        val found = NgaCollection().found("japanese footbridge")

        assertEquals(listOf("74796"), found.map { it.id })
    }

    @Test
    fun everyCuratedPaintingHasHttpsImagesATitleAndAnArtist() {
        val artworks = NgaCuratedArtworks.artworks

        assertTrue(artworks.isNotEmpty())
        artworks.forEach { artwork ->
            assertEquals(ArtSource.Nga, artwork.source, artwork.id)
            assertTrue(artwork.imageUrl.startsWith("https://"), artwork.id)
            assertTrue(artwork.thumbnailUrl.startsWith("https://"), artwork.id)
            assertTrue(artwork.objectUrl.startsWith("https://"), artwork.id)
            assertTrue(artwork.title.isNotBlank(), artwork.id)
            assertTrue(artwork.artist.isNotBlank(), artwork.id)
        }
    }

    @Test
    fun curatedKeysAreUnique() {
        val keys = NgaCuratedArtworks.artworks.map { it.key }

        assertEquals(keys.size, keys.toSet().size)
    }
}
