package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import kotlin.test.Test
import kotlin.test.assertEquals

/** What version 0.1.3 wrote beside an export: the credit and nothing else. */
private const val OLD_FILE =
    """{"title":"Olive Trees","artist":"Vincent van Gogh","date":"1889","source":"The Met",""" +
        """"sourceUrl":"https://example.org/437998","license":"CC0"}"""

class ExportNoteTest {
    private val credit =
        ArtworkCredit("Olive Trees", "Vincent van Gogh", "1889", "The Met", "https://example.org/437998", "CC0")

    @Test
    fun anOldFileStillGivesItsCredit() {
        assertEquals(ExportNote(credit, source = null), ExportNote.decode(OLD_FILE))
    }

    @Test
    fun aMuseumPictureKeepsItsCreditAndItsAddress() {
        val note = ExportNote(credit, ImageSource.Remote("https://example.org/full.jpg", credit))
        assertEquals(note, ExportNote.decode(note.encode()))
    }

    @Test
    fun aPhotoKeepsItsAddress() {
        val note = ExportNote(credit = null, ImageSource.Local("content://media/picker/0/photo/7"))
        assertEquals(note, ExportNote.decode(note.encode()))
    }

    @Test
    fun aBrokenFileIsOnlyAMissingTitle() {
        assertEquals(ExportNote(null, null), ExportNote.decode(""))
        assertEquals(ExportNote(null, null), ExportNote.decode("[1, 2"))
        // A source this version does not know leaves the credit readable.
        val later = OLD_FILE.dropLast(1) + ""","madeFrom":{"type":"Later","id":1}}"""
        assertEquals(ExportNote(credit, null), ExportNote.decode(later))
    }
}
