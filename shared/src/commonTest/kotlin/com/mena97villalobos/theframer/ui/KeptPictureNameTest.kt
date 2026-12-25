package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NEVER = 0L

private fun credit(title: String, artist: String = "", date: String = "") = ArtworkCredit(
    title = title,
    artist = artist,
    date = date,
    source = "The Met",
    sourceUrl = "https://example.test/1",
    license = "CC0",
)

private fun kept(credit: ArtworkCredit?, hasNote: Boolean = true) =
    ExportedImage("/exports/a.jpg", 3840, 2160, 9, credit, NEVER, source = null, hasNote)

class KeptPictureNameTest {
    @Test
    fun anExportNobodyNotedIsNotCalledAPhoto() {
        // Version 0.1.3 kept paintings and photos alike without a note.
        assertEquals("Earlier picture", kept(credit = null, hasNote = false).displayTitle())
        assertEquals("Your photo", kept(credit = null).displayTitle())
    }

    @Test
    fun aMuseumPictureKeepsItsTitleWithoutTheMuseumsBrackets() {
        assertEquals("Landscape", kept(credit("[Landscape]")).displayTitle())
    }

    @Test
    fun aScreenReaderHearsTheArtistOnlyWhenThereIsOne() {
        assertEquals("Skiffs by Gustave Caillebotte", kept(credit("Skiffs", "Gustave Caillebotte")).spokenTitle())
        assertEquals("Sailboat on the Nile", kept(credit("Sailboat on the Nile")).spokenTitle())
        assertEquals("Your photo", kept(credit = null).spokenTitle())
    }

    @Test
    fun theLineUnderTheTitleIsNeverEmpty() {
        assertEquals("Gustave Caillebotte", kept(credit("Skiffs", "Gustave Caillebotte", "1877")).support())
        assertEquals("1899", kept(credit("Sailboat on the Nile", date = "1899")).support())
    }
}
