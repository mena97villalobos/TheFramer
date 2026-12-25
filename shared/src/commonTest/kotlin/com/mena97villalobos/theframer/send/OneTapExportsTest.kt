package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExifOrientation
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.MemoryExports
import com.mena97villalobos.theframer.fit.OriginalImage
import com.mena97villalobos.theframer.fit.PictureCrop
import com.mena97villalobos.theframer.fit.PixelRect
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private val skaters = ImageSource.Local("https://example.test/skaters.jpg")
private val niagara = ImageSource.Local("https://example.test/niagara.jpg")

@OptIn(ExperimentalCoroutinesApi::class)
class OneTapExportsTest {
    private val folder = MemoryExports()
    private var opened = 0

    private fun TestScope.library() = ExportLibrary(folder, this, folder::write)

    private fun cropOf(source: ImageSource) =
        PictureCrop(OriginalImage(source, 4000, 3000, ExifOrientation.Normal), PixelRect(0, 375, 4000, 2250))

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
    fun theEditorSendsTheSameFileWhileTheCropIsNotMoved() = runTest {
        val library = library()
        val sent = oneTap(library).fileFor(skaters)
        assertEquals(sent, library.fileFor(cropOf(skaters)))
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
