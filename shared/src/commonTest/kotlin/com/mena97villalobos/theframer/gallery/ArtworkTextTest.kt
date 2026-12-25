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
    fun warnsOnlyWhenTheTvCutsALot() {
        assertNull(cropNote(60))
        assertEquals("The TV shows 45% of this picture. Adjust it to choose which part.", cropNote(45))
    }
}
