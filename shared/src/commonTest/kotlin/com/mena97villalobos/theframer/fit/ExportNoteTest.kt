package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    private val original = OriginalImage(
        source = ImageSource.Remote("https://example.org/full.jpg", credit),
        rawWidth = 4000,
        rawHeight = 3000,
        orientation = ExifOrientation.Rotate90,
        bytes = 5_000_000,
    )
    private val crop = PictureCrop(original, PixelRect(0, 1000, 3000, 1688), isDefault = true)

    @Test
    fun aNoteKnowsWhatItsFileShows() {
        val note = ExportNote.decode(ExportNote(crop).encode())
        assertEquals(ExportNote(crop), note)
        assertTrue(note.shows(crop))
        assertTrue(note.isDefaultOf(original.source as ImageSource.Remote))
        // Chosen by hand it is the same picture on the TV.
        assertTrue(note.shows(crop.copy(isDefault = false)))
    }

    @Test
    fun anythingElseIsAnotherFile() {
        val note = ExportNote(crop)
        assertFalse(note.shows(crop.copy(rect = PixelRect(0, 1001, 3000, 1688))))
        assertFalse(note.shows(crop.copy(original = original.copy(orientation = ExifOrientation.Rotate270))))
        assertFalse(note.shows(crop.copy(original = original.copy(bytes = 5_000_001))))
        val elsewhere = ImageSource.Remote("https://example.org/other.jpg", credit)
        assertFalse(note.shows(crop.copy(original = original.copy(source = elsewhere))))
        assertFalse(note.isDefaultOf(elsewhere))
    }

    @Test
    fun aDefaultOfAnOlderRuleIsNotTheDefaultNow() {
        val note = ExportNote(crop)
        val older = note.copy(part = note.part?.copy(defaultRule = DEFAULT_CROP_RULE - 1))
        assertFalse(older.isDefaultOf(original.source as ImageSource.Remote))
        assertTrue(older.shows(crop))
    }

    @Test
    fun aFileFromBeforeSaysNothingAboutItsCrop() {
        val before = ExportNote(credit, original.source)
        assertFalse(before.shows(crop))
        assertFalse(before.isDefaultOf(original.source as ImageSource.Remote))
        assertFalse(ExportNote.decode(OLD_FILE).shows(crop))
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
