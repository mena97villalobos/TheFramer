package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals

class PersonNamesTest {
    @Test
    fun aCatalogueEntryReadsAsTheNameItStandsFor() {
        // As Wellcome's catalogue wrote them on 2026-12-25.
        val names = mapOf(
            "Thévenin, Charles, 1764-1838" to "Charles Thévenin",
            "Keating, Edward, 1825 or 1826-" to "Edward Keating",
            "Hall, Sidney, active 1817" to "Sidney Hall",
            "Hulley, Thomas, -1847" to "Thomas Hulley",
            "Reynolds, J., active 1852" to "J. Reynolds",
            "Smith, Anne, approximately 1790-" to "Anne Smith",
            "Beresford, G. de la Poer (George de la Poer), 1864-1938" to "G. de la Poer Beresford",
            "Matsuzaki." to "Matsuzaki",
            "Walter Hood Fitch" to "Walter Hood Fitch",
        )

        assertEquals(names, names.mapValues { (entry, _) -> nameFromCatalogue(entry) })
    }

    @Test
    fun aNameWithTwoCommasIsNotTurnedAround() {
        assertEquals("Landseer, Edwin Henry, Sir", nameFromCatalogue("Landseer, Edwin Henry, Sir, 1802-1873"))
    }
}
