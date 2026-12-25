package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvPresence
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NAME = "Living room Frame"

class TvRowTest {
    private fun away(presence: TvPresence) = TvLinkStatus.Away(NAME, presence = presence).rowWords()

    @Test
    fun beforeTheFirstTvTheRowSaysWhatItIsFor() {
        val words = TvRowWords("Connect your TV", "Needed once, before the first picture.")
        assertEquals(words, TvLinkStatus.None.rowWords())
    }

    @Test
    fun aTvThatCanTakeAPictureIsReadyWhetherConnectedOrOnlyAwake() {
        val ready = TvRowWords(NAME, "Its pictures and slideshow", TvRowChip.Ready)
        assertEquals(ready, TvLinkStatus.Ready(NAME).rowWords())
        assertEquals(ready, away(TvPresence.Awake))
    }

    @Test
    fun aTvThatIsNotThereSaysWhatToDo() {
        val missing = away(TvPresence.NotFound)
        assertEquals("Turn it on, or check that the phone is on the same Wi-Fi.", missing.support)
        assertEquals(TvRowChip.NotFound, missing.chip)
        assertEquals(TvRowChip.Ready, away(TvPresence.Asleep).chip)
    }

    @Test
    fun whileItIsLookedForThereIsASpinnerAndNoWord() {
        assertEquals(TvRowWords(NAME, "Its pictures and slideshow", busy = "Checking"), away(TvPresence.Checking))
        val connecting = TvLinkStatus.Connecting(NAME, needsAllow = false)
        assertEquals(TvRowWords(NAME, "Its pictures and slideshow", busy = "Connecting"), connecting.rowWords())
    }

    @Test
    fun whatIsBehindTheRowGivesWayToWhatTheUserHasToDo() {
        assertEquals("Its pictures and slideshow", away(TvPresence.Unknown).support)
        val allow = TvLinkStatus.Connecting(NAME, needsAllow = true).rowWords()
        assertEquals("Press Allow on the TV", allow.support)
    }
}
