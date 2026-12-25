package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private val kinds = listOf(GalleryKind.Paintings, GalleryKind.Drawings, GalleryKind.Space)

class GallerySearchTest {
    private val winter = GalleryTheme("Winter", GalleryStart(GalleryKind.Paintings, "winter"))
    private val nightSky = GalleryTheme("Night sky", GalleryStart(GalleryKind.Space, "Milky Way"))

    private fun open(start: GalleryStart = GalleryStart()) = GallerySearch(start, kinds)

    @Test
    fun changingTheKindSearchesForWhatTheFieldSaysNow() {
        val search = open()
        search.type("monet")
        search.submit()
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
        search.submit()
        assertEquals("monet", search.request.query)
        search.type("")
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
