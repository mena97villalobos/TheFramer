package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ExportLibraryTest {
    private val folder = MemoryExports()
    private val photo = OriginalImage(
        source = ImageSource.Local("content://photos/1"),
        rawWidth = 4000,
        rawHeight = 3000,
        orientation = ExifOrientation.Normal,
        bytes = 2_500_000,
    )
    private val crop = PictureCrop(photo, PixelRect(0, 375, 4000, 2250))

    private fun TestScope.library(export: suspend (PictureCrop) -> Unit = {}) = ExportLibrary(folder, this) {
        export(it)
        folder.write(it)
    }

    @Test
    fun sendingTheSameCropTwiceMakesOneFile() = runTest {
        val library = library()
        val first = library.fileFor(crop)
        // At once, without waiting for anything else: the file is among the kept ones when the first call returns.
        assertEquals(first, library.fileFor(crop.copy()))
        assertEquals(1, folder.written)
        assertEquals(listOf(first), library.exports.value)
    }

    @Test
    fun afterARestartTheSameCropIsStillTheSameFile() = runTest {
        val first = library().fileFor(crop)
        val another = library().fileFor(crop.copy(rect = PixelRect(0, 500, 4000, 2250)))
        assertEquals(first, library().fileFor(crop))
        assertEquals(2, folder.written)
        // And it is the newest again, so that it does not make room for the next one.
        assertEquals(listOf(first, another), folder.list())
    }

    @Test
    fun savingAndSendingAtTheSameMomentMakeOneFile() = runTest {
        val written = CompletableDeferred<Unit>()
        val library = library { written.await() }
        val saved = async { library.fileFor(crop) }
        val sent = async { library.fileFor(crop) }
        runCurrent()
        written.complete(Unit)
        assertEquals(saved.await(), sent.await())
        assertEquals(1, folder.written)
    }

    @Test
    fun anotherCropIsAnotherFileAndTheFirstOneIsStillKnown() = runTest {
        val library = library()
        val first = library.fileFor(crop)
        val moved = library.fileFor(crop.copy(rect = PixelRect(0, 500, 4000, 2250)))
        val turned = library.fileFor(crop.copy(original = photo.copy(orientation = ExifOrientation.Rotate180)))
        assertEquals(3, setOf(first, moved, turned).size)
        assertEquals(first, library.fileFor(crop))
        assertEquals(3, folder.written)
    }

    @Test
    fun aPhotoEditedOnThePhoneIsExportedAgain() = runTest {
        val library = library()
        val before = library.fileFor(crop)
        // The gallery app saved over it: the same address and measures, another file.
        val after = library.fileFor(crop.copy(original = photo.copy(bytes = 2_612_345)))
        assertNotEquals(before, after)
    }

    @Test
    fun aFileTheUserDeletedIsMadeAgain() = runTest {
        val library = library()
        val first = library.fileFor(crop)
        library.delete(first)
        advanceUntilIdle()
        assertNotEquals(first, library.fileFor(crop))
        assertEquals(2, folder.written)
    }

    @Test
    fun anExportThatFailedIsTriedAgain() = runTest {
        var tries = 0
        val library = library { if (tries++ == 0) throw PictureProblem("The phone has no room for the picture.") }
        assertFailsWith<PictureProblem> { library.fileFor(crop) }
        assertEquals(library.fileFor(crop), library.exports.value.single())
    }
}
