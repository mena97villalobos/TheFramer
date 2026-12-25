package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExportFiles
import com.mena97villalobos.theframer.fit.ExportLibrary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private val skaters = ImageSource.Local("https://example.test/skaters.jpg")
private val niagara = ImageSource.Local("https://example.test/niagara.jpg")

/** An exports folder in memory. */
private class MemoryExports : ExportFiles {
    val files = mutableListOf<ExportedImage>()

    override suspend fun list(): List<ExportedImage> = files.toList()

    override suspend fun delete(path: String) {
        files.removeAll { it.path == path }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OneTapExportsTest {
    private val folder = MemoryExports()

    private fun TestScope.library() = ExportLibrary(folder, this)

    /** Each export writes a new file, as the real one does. */
    private fun oneTap(library: ExportLibrary) = OneTapExports(library) {
        ExportedImage(path = "/exports/${folder.files.size}.jpg", width = 3840, height = 2160, sizeBytes = 9)
            .also { file -> folder.files.add(0, file) }
    }

    @Test
    fun aNewFileJoinsTheKeptExports() = runTest {
        val library = library()
        val file = oneTap(library).fileFor(skaters)
        advanceUntilIdle()
        assertEquals(listOf(file), library.exports.value)
    }

    @Test
    fun theSameArtworkIsExportedOnce() = runTest {
        val exports = oneTap(library())
        val first = exports.fileFor(skaters)
        advanceUntilIdle()
        assertNotEquals(first, exports.fileFor(niagara))
        advanceUntilIdle()
        assertEquals(first, exports.fileFor(skaters))
        assertEquals(2, folder.files.size)
    }

    @Test
    fun aFileThatWasDeletedIsMadeAgain() = runTest {
        val library = library()
        val exports = oneTap(library)
        val first = exports.fileFor(skaters)
        advanceUntilIdle()
        exports.fileFor(niagara)
        library.delete(first)
        advanceUntilIdle()
        exports.fileFor(skaters)
        assertEquals(2, folder.files.size)
    }
}
