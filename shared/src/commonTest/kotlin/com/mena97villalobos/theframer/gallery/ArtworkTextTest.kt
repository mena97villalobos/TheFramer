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
    fun aMissingDateLeavesNoCommaBehind() {
        val work = testArtwork("1")
        assertEquals("Artist, 1889", work.byline)
        assertEquals("Artist", work.copy(date = "").byline)
    }

    @Test
    fun knowsHowMuchOfAPictureTheTvShows() {
        assertEquals(100, percentOnTv(16f / 9))
        assertEquals(75, percentOnTv(4f / 3))
        assertEquals(56, percentOnTv(1f))
        assertEquals(45, percentOnTv(4f / 5))
        // A panorama loses its sides.
        assertEquals(59, percentOnTv(3f))
    }

    @Test
    fun warnsOnlyWhenTheTvCutsALot() {
        assertNull(cropNote(4f / 3))
        assertEquals("The TV shows 45% of this picture. Adjust it to choose which part.", cropNote(4f / 5))
    }
}
