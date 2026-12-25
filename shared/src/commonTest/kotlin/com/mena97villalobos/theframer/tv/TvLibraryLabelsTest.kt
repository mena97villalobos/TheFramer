package com.mena97villalobos.theframer.tv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Stands for the phone's own way to write a day, and knows, like it, that there is no month 0. */
private fun label(year: Int, month: Int, day: Int): String? = "$day/$month/$year".takeIf { month > 0 }

class TvLibraryLabelsTest {
    @Test
    fun theDayIsWrittenTheWayTheAppWritesDays() {
        assertEquals("19/12/2026", sentDay("2026:12:19 12:05:33", ::label))
        assertEquals("3/3/2025", sentDay(" 2025:03:03 12:05:33 ", ::label))
    }

    @Test
    fun aDateTheTvMadeUpIsNoDate() {
        assertNull(sentDay(null, ::label))
        assertNull(sentDay("", ::label))
        assertNull(sentDay("yesterday", ::label))
        assertNull(sentDay("0000:00:00 00:00:00", ::label))
    }

    @Test
    fun aPictureIsNamedByItsTitleThenItsDay() {
        val picture = TvPicture("MY_F0001", inSlideshow = false)
        assertEquals("Picture on the TV", picture.displayTitle)
        assertEquals("Picture sent Dec 19", picture.copy(sentOn = "Dec 19").displayTitle)
        assertEquals("Olive Trees", picture.copy(sentOn = "Dec 19", title = "Olive Trees").displayTitle)
    }

    @Test
    fun picturesOfTheSameDayAreToldApartByTheirPlace() {
        val picture = TvPicture("MY_F0001", inSlideshow = false, sentOn = "Dec 19")
        assertEquals("Picture 3 of 14, sent Dec 19", picture.spokenTitle(place = 3, count = 14))
        assertEquals("Picture 3 of 14", picture.copy(sentOn = null).spokenTitle(place = 3, count = 14))
        assertEquals("Olive Trees", picture.copy(title = "Olive Trees").spokenTitle(place = 3, count = 14))
    }

    @Test
    fun theSlideshowReadsInAFewWords() {
        val picks = SlideshowReport(SlideshowSource.Picked, 15, shuffle = true)
        assertEquals("every 15 minutes, My picks, shuffled", describe(picks))
        assertEquals("off", describe(picks.copy(source = SlideshowSource.Off, minutes = null)))
    }
}
