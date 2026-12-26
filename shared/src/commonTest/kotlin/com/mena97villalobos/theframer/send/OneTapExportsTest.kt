package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExifOrientation
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.MemoryExports
import com.mena97villalobos.theframer.fit.OriginalImage
import com.mena97villalobos.theframer.fit.PaintedMargin
import com.mena97villalobos.theframer.fit.PictureCrop
import com.mena97villalobos.theframer.fit.PixelRect
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private fun artwork(title: String) = ImageSource.Remote(
    url = "https://example.test/$title.jpg",
    credit = ArtworkCredit(title, "Artist", "1889", "Museum", "https://example.test/$title", "CC0"),
)

@OptIn(ExperimentalCoroutinesApi::class)
class OneTapExportsTest {
    private val skaters = artwork("skaters")
    private val niagara = artwork("niagara")
    private val folder = MemoryExports()
    private var opened = 0

    private fun TestScope.library() = ExportLibrary(folder, this, folder::write)

    private fun cropOf(source: ImageSource, isDefault: Boolean = true) = PictureCrop(
        original = OriginalImage(source, 4000, 3000, ExifOrientation.Normal, bytes = 5_000_000),
        rect = PixelRect(0, 375, 4000, 2250),
        isDefault = isDefault,
    )

    private fun oneTap(library: ExportLibrary) = OneTapExports(library) { source ->
        opened++
        cropOf(source)
    }

    @Test
    fun aNewFileJoinsTheKeptExports() = runTest {
        val library = library()
        val file = oneTap(library).fileFor(skaters)
        assertEquals(listOf(file), library.exports.value)
    }

    @Test
    fun theSameArtworkIsOpenedAndExportedOnce() = runTest {
        val exports = oneTap(library())
        val first = exports.fileFor(skaters)
        assertNotEquals(first, exports.fileFor(niagara))
        assertEquals(first, exports.fileFor(skaters))
        assertEquals(2, folder.written)
        assertEquals(2, opened)
    }

    @Test
    fun afterARestartItIsStillTheSameFile() = runTest {
        val first = oneTap(library()).fileFor(skaters)
        val library = library()
        // The museum has corrected its credit in the meantime.
        val corrected = skaters.copy(credit = skaters.credit.copy(date = "c. 1889"))
        assertEquals(first, oneTap(library).fileFor(corrected))
        assertEquals(listOf(first), library.exports.value)
        assertEquals(1, folder.written)
        assertEquals(1, opened)
    }

    @Test
    fun theEditorSendsTheSameFileWhileTheCropIsNotMoved() = runTest {
        val library = library()
        val sent = oneTap(library).fileFor(skaters)
        assertEquals(sent, library.fileFor(cropOf(skaters)))
    }

    @Test
    fun aCropTheUserChoseIsNotTakenForTheDefault() = runTest {
        val library = library()
        val chosen = library.fileFor(cropOf(skaters, isDefault = false).copy(rect = PixelRect(900, 900, 1600, 900)))
        assertNotEquals(chosen, oneTap(library).fileFor(skaters))
    }

    @Test
    fun aPictureKeptInAMarginIsNotWhatTheNextTapSends() = runTest {
        val library = library()
        // Even one that is wrongly called the default.
        val inMargin = cropOf(skaters).copy(margin = PaintedMargin(PixelRect(560, 320, 2720, 1520), argb = -1))
        val kept = library.fileFor(inMargin)
        assertNotEquals(kept, oneTap(library).fileFor(skaters))
    }

    @Test
    fun aFileThatWasDeletedIsMadeAgain() = runTest {
        val library = library()
        val exports = oneTap(library)
        val first = exports.fileFor(skaters)
        library.delete(first)
        advanceUntilIdle()
        assertNotEquals(first, exports.fileFor(skaters))
        assertEquals(2, folder.written)
    }
}
