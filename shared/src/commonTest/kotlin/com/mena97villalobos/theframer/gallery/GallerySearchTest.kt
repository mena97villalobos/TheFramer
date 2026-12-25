package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private val sources =
    listOf(ArtSource.Met, ArtSource.Chicago, ArtSource.ChicagoDrawings, ArtSource.Nasa, ArtSource.NasaEarth)

class GallerySearchTest {
    private val winter = GalleryTheme(
        label = "Winter",
        start = GalleryStart(GalleryKind.Paintings, "winter"),
        kinds = setOf(GalleryKind.Paintings, GalleryKind.Drawings),
    )
    private val nightSky = GalleryTheme("Night sky", GalleryStart(GalleryKind.Space, "Milky Way"))

    private val earth = GalleryTheme("Earth", GalleryStart(GalleryKind.Space, source = ArtSource.NasaEarth))

    private fun open(start: GalleryStart = GalleryStart()) = GallerySearch(start, sources)

    @Test
    fun changingTheKindSearchesForWhatTheFieldSaysNow() {
        val search = open()
        search.type("monet")
        search.searchFor(search.field)
        search.type("hiroshige ")
        search.showKind(GalleryKind.Drawings)
        assertEquals(FeedRequest(GalleryKind.Drawings, query = "hiroshige"), search.request)
        assertEquals("hiroshige", search.field)
    }

    @Test
    fun changingTheKindGoesBackToAllCollections() {
        val search = open()
        search.showCollection(ArtSource.Chicago)
        search.showKind(GalleryKind.Drawings)
        assertNull(search.request.source)
    }

    @Test
    fun theKindOnTheScreenKeepsItsCollection() {
        val search = open()
        search.showCollection(ArtSource.Chicago)
        search.showKind(GalleryKind.Paintings)
        assertEquals(ArtSource.Chicago, search.request.source)
    }

    @Test
    fun typingWaitsForTheSearchKeyButEmptyingDoesNot() {
        val search = open()
        search.type("monet")
        assertEquals("", search.request.query)
        search.searchFor(search.field)
        assertEquals("monet", search.request.query)
        search.type("")
        assertEquals("", search.request.query)
    }

    @Test
    fun searchingInTheBarShowsInTheFieldAndKeepsTheCollection() {
        val search = open()
        search.showCollection(ArtSource.Chicago)
        search.searchFor(" monet ")
        assertEquals(FeedRequest(GalleryKind.Paintings, ArtSource.Chicago, "monet"), search.request)
        assertEquals("monet", search.field)
        search.searchFor(" ")
        assertEquals("", search.request.query)
    }

    @Test
    fun aThemeSearchesAndTheSecondTapClears() {
        val search = open()
        search.showCollection(ArtSource.Chicago)
        search.toggle(winter)
        assertEquals(FeedRequest(GalleryKind.Paintings, ArtSource.Chicago, "winter"), search.request)
        assertEquals("winter", search.field)
        search.toggle(winter)
        assertEquals(FeedRequest(GalleryKind.Paintings, ArtSource.Chicago), search.request)
        assertEquals("", search.field)
    }

    @Test
    fun aThemeOfAnotherKindGoesThereAndAsksEveryone() {
        val search = open()
        search.showCollection(ArtSource.Chicago)
        search.toggle(nightSky)
        assertEquals(FeedRequest(GalleryKind.Space, source = null, query = "Milky Way"), search.request)
    }

    @Test
    fun aThemeThatWorksInTheKindOnTheScreenStaysThere() {
        val search = open()
        search.showKind(GalleryKind.Drawings)
        search.toggle(winter)
        assertEquals(FeedRequest(GalleryKind.Drawings, query = "winter"), search.request)
        search.showKind(GalleryKind.Space)
        search.toggle(winter)
        assertEquals(FeedRequest(GalleryKind.Paintings, query = "winter"), search.request)
    }

    @Test
    fun aThemeThatIsACollectionGoesBackToAllOfThem() {
        val search = open()
        search.toggle(earth)
        assertEquals(FeedRequest(GalleryKind.Space, ArtSource.NasaEarth), search.request)
        search.toggle(earth)
        assertEquals(FeedRequest(GalleryKind.Space), search.request)
    }

    @Test
    fun opensOnTheCollectionItIsSentTo() {
        assertEquals(ArtSource.NasaEarth, open(earth.start).request.source)
        assertNull(open(GalleryStart(GalleryKind.Space, source = ArtSource.Eso)).request.source)
    }

    @Test
    fun opensOnTheFirstKindWhenTheOneAskedForHasNoSource() {
        assertEquals(GalleryKind.Paintings, open(GalleryStart(GalleryKind.Maps, "rome")).request.kind)
        assertEquals("rome", open(GalleryStart(GalleryKind.Maps, "rome")).field)
    }

    @Test
    fun surviveARestartWithTheTextThatWasOnlyTyped() {
        val search = open()
        search.showCollection(ArtSource.Chicago)
        search.type("mon")
        val saved = with(GallerySearch.Saver) { SaverScope { true }.save(search) }
        val restored = assertNotNull(GallerySearch.Saver.restore(assertNotNull(saved)))
        assertEquals(search.request, restored.request)
        assertEquals("mon", restored.field)
    }
}
