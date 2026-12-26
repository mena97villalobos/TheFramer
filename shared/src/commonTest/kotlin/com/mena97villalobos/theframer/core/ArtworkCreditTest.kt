package com.mena97villalobos.theframer.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ArtworkCreditTest {
    @Test
    fun aPictureThatLeavesTheAppTakesItsWholeCreditAlong() {
        val credit = ArtworkCredit(
            title = "[The Pillars of Creation]",
            artist = "ESO/A. Astronomer",
            date = "",
            source = "European Southern Observatory",
            sourceUrl = "https://example.org/picture",
            license = "CC BY 4.0",
        )
        val lines = listOf(
            "The Pillars of Creation",
            "ESO/A. Astronomer",
            "European Southern Observatory",
            "CC BY 4.0",
            "https://example.org/picture",
        )
        assertEquals(lines, credit.asText().lines())
    }
}
