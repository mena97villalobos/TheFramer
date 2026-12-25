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
        val ready = TvRowWords(NAME, chip = TvRowChip.Ready)
        assertEquals(ready, TvLinkStatus.Ready(NAME).rowWords())
        assertEquals(ready, away(TvPresence.Awake))
    }

    @Test
    fun aTvThatIsNotThereSaysWhatToDo() {
        val missing = away(TvPresence.NotFound)
        assertEquals("Turn it on, or check that the phone is on the same Wi-Fi.", missing.support)
        assertEquals(TvRowChip.NotFound, missing.chip)
        assertEquals(TvRowWords(NAME, chip = TvRowChip.Asleep), away(TvPresence.Asleep))
    }

    @Test
    fun whileItIsLookedForThereIsASpinnerAndNoWord() {
        assertEquals(TvRowWords(NAME, busy = "Checking"), away(TvPresence.Checking))
        val connecting = TvLinkStatus.Connecting(NAME, needsAllow = false)
        assertEquals(TvRowWords(NAME, busy = "Connecting"), connecting.rowWords())
        assertEquals("Press Allow on the TV", connecting.copy(needsAllow = true).rowWords().support)
    }

    @Test
    fun aTvNobodyLookedForYetIsOnlyNamed() {
        assertEquals(TvRowWords(NAME), away(TvPresence.Unknown))
    }
}
