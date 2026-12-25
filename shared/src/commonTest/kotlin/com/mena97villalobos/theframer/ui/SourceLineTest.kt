package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.gallery.ArtSource
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceLineTest {
    @Test
    fun aMuseumWithSeveralKindsIsOneLine() {
        val lines = sourceLines(listOf(ArtSource.Met, ArtSource.Nga, ArtSource.MetPhotographs))
        assertEquals(
            listOf(
                SourceLine(
                    "The Metropolitan Museum of Art, Open Access",
                    "Paintings, photographs. CC0 1.0 Universal (public domain)",
                ),
                SourceLine("National Gallery of Art, Washington", "Paintings. CC0 1.0 Universal (public domain)"),
            ),
            lines,
        )
    }

    @Test
    fun everySourceTheAppKnowsIsNamed() {
        val names = sourceLines(ArtSource.entries).map { it.name }
        assertEquals(ArtSource.entries.map { it.creditName }.toSet(), names.toSet())
        assertEquals(names.size, names.toSet().size)
    }
}
