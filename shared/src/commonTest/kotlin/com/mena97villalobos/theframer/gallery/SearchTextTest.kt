package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchTextTest {
    @Test
    fun accentsAndCaseGo() {
        assertEquals(" konigstein ", searchText("Königstein"))
        assertEquals(" eero jarnefelt ", searchText("Eero Järnefelt"))
        assertEquals(" oeuvres d ingres ", searchText("Œuvres d Ingres"))
    }

    @Test
    fun everythingBetweenWordsIsASpace() {
        assertEquals(listOf("sea", "near", "skagen", "1884"), searchWords("Sea, near Skagen (1884)"))
    }

    @Test
    fun apostrophesLeaveNoGap() {
        assertEquals(listOf("birds", "eye"), searchWords("Bird's-eye"))
        assertEquals(listOf("okeeffe"), searchWords("O’Keeffe"))
    }

    @Test
    fun punctuationAloneHasNoWords() {
        assertEquals(emptyList(), searchWords(" ?! ... "))
    }

    @Test
    fun otherAlphabetsAreKept() {
        assertEquals(listOf("北斎", "москва"), searchWords("北斎, Москва"))
    }
}
