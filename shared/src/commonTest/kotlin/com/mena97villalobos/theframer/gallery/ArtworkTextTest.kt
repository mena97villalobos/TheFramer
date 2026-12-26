package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArtworkTextTest {
    private fun titled(title: String) = testArtwork("1", title = title).shownTitle

    @Test
    fun dropsBracketsOnlyAroundAWholeTitle() {
        assertEquals("Landscape", titled("[Landscape]"))
        assertEquals("Olive Trees", titled("Olive Trees"))
        assertEquals("[Two Men] and [a Boat]", titled("[Two Men] and [a Boat]"))
        assertEquals("View of Rome [recto]", titled("View of Rome [recto]"))
        assertEquals("[]", titled("[]"))
    }

    @Test
    fun twoHyphensBecomeAColonButAHyphenInAWordStays() {
        assertEquals("Seagull Nebula: Running Chicken", titled("Seagull Nebula -- Running Chicken"))
        assertEquals("Bird's-eye view of Boston", titled("Bird's-eye view of Boston"))
    }

    @Test
    fun whatIsNotKnownLeavesNothingBehind() {
        val work = testArtwork("1")
        assertEquals("Artist, 1889", work.byline)
        assertEquals("Artist", work.copy(date = "").byline)
        assertEquals("1889", work.copy(artist = "").byline)
        assertEquals("Work 1 by Artist", work.spokenName)
        assertEquals("Work 1", work.copy(artist = "").spokenName)
    }

    @Test
    fun searchesForTheArtistsNameAlone() {
        fun by(artist: String, source: ArtSource = ArtSource.Met) =
            testArtwork("1", source).copy(artist = artist).artistQuery
        assertEquals("Claude Monet", by("Claude Monet"))
        assertEquals("Canaletto", by("Canaletto (Giovanni Antonio Canal)"))
        assertEquals("Paul Signac", by("Paul Signac, French, 1863"))
        assertNull(by("Unknown artist"))
        assertNull(by(""))
        assertNull(by("NASA, ESA, and STScI", ArtSource.EsaSpace))
    }

    @Test
    fun warnsOnlyWhenTheTvCutsALot() {
        assertNull(cropNote(60))
        assertEquals(
            "The TV shows 45% of this picture. Adjust it to choose which part, or to show all of it in a margin.",
            cropNote(45),
        )
    }

    @Test
    fun alwaysSaysItNextToTheWholePicture() {
        val note = "The TV shows 75% of this picture. Adjust it to choose which part, or to show all of it in a margin."
        assertEquals(note, cropNote(75, always = true))
        assertEquals("The TV shows all of this picture.", cropNote(100, always = true))
        assertNull(cropNote(100))
    }
}
