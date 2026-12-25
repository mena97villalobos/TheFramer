package com.mena97villalobos.theframer.tv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val NOW = "2026:12:25 03:00:00"

class TvLibraryLabelsTest {
    @Test
    fun theDayReadsWithoutTheYearOnlyThisYear() {
        assertEquals("19 December", sentDay("2026:12:19 12:05:33", NOW))
        assertEquals("3 March 2025", sentDay("2025:03:03 12:05:33", NOW))
    }

    @Test
    fun aDateTheTvMadeUpIsNoDate() {
        assertNull(sentDay(null, NOW))
        assertNull(sentDay("", NOW))
        assertNull(sentDay("yesterday", NOW))
        assertNull(sentDay("0000:00:00 00:00:00", NOW))
    }

    @Test
    fun aPictureIsNamedByItsTitleThenItsDay() {
        val picture = TvPicture("MY_F0001", inSlideshow = false)
        assertEquals("Picture on the TV", picture.displayTitle)
        assertEquals("Picture sent 19 December", picture.copy(sentOn = "19 December").displayTitle)
        assertEquals("Olive Trees", picture.copy(sentOn = "19 December", title = "Olive Trees").displayTitle)
    }

    @Test
    fun theSlideshowReadsInAFewWords() {
        val picks = SlideshowReport(SlideshowSource.Picked, 15, shuffle = true)
        assertEquals("every 15 minutes, my picks, shuffled", describe(picks))
        assertEquals("off", describe(picks.copy(source = SlideshowSource.Off, minutes = null)))
    }
}
