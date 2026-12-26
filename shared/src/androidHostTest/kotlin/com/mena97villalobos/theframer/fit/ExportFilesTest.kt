package com.mena97villalobos.theframer.fit

import android.content.Context
import android.content.ContextWrapper
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExportFilesTest {
    private val files: File = createTempDirectory("files").toFile()
    private val credit = ArtworkCredit("Skiffs", "Gustave Caillebotte", "1877", "NGA", "https://example.test/1", "CC0")

    @BeforeTest
    fun setUp() {
        AndroidAppContext.init(
            object : ContextWrapper(null) {
                override fun getApplicationContext(): Context = this

                override fun getFilesDir(): File = files
            },
        )
    }

    @AfterTest
    fun cleanUp() {
        files.deleteRecursively()
    }

    private fun export(name: String, note: ExportNote?): File = File(exportsDir(), name).apply {
        writeBytes(byteArrayOf(1))
        note?.let { writeNote(this, it) }
    }

    private val painting = OriginalImage(
        source = ImageSource.Remote("https://example.test/skiffs.jpg", credit),
        rawWidth = 4000,
        rawHeight = 3000,
        orientation = ExifOrientation.Normal,
        bytes = 5_000_000,
    )
    private val crop = PictureCrop(painting, PixelRect(0, 375, 4000, 2250), isDefault = true)

    @Test
    fun theFolderRemembersWhatEachFileShows() = runBlocking {
        val old = export("frame-0.jpg", ExportNote(credit, painting.source))
        val sent = export("frame-1.jpg", ExportNote(crop))
        val moved = export("frame-2.jpg", ExportNote(crop.copy(rect = PixelRect(0, 0, 4000, 2250), isDefault = false)))
        listOf(old, sent, moved).forEachIndexed { index, file -> file.setLastModified(1_000_000L * (index + 1)) }
        // A new instance each time, as after a restart of the app.
        assertEquals(sent.path, createExportFiles().reuse { it.shows(crop) }?.path)
        assertEquals(sent.path, createExportFiles().list().first().path, "it is the newest again")
        val artwork = painting.source as ImageSource.Remote
        assertEquals(sent.path, createExportFiles().reuse { it.isDefaultOf(artwork) }?.path)
        createExportFiles().delete(sent.path)
        assertNull(createExportFiles().reuse { it.shows(crop) })
    }

    @Test
    fun aKeptPictureCarriesHowItShowsWhatItWasMadeFrom() = runBlocking {
        export("frame-1.jpg", ExportNote(crop))
        export("frame-2.jpg", ExportNote(credit, painting.source))
        val kept = createExportFiles().list().associateBy { File(it.path).name }
        assertEquals(ExportedPart(crop), kept.getValue("frame-1.jpg").adjustment?.let(ExportedPart::decode))
        assertNull(kept.getValue("frame-2.jpg").adjustment)
    }

    @Test
    fun aFileThatMadeRoomForNewerOnesIsForgotten() = runBlocking {
        export("frame-0.jpg", ExportNote(crop)).setLastModified(1_000_000L)
        repeat(EXPORTS_KEPT) { export("frame-${it + 1}.jpg", ExportNote(credit, source = null)) }
        assertNull(createExportFiles().reuse { it.shows(crop) })
    }

    @Test
    fun anExportWithoutANoteFileSaysSo() = runBlocking {
        // 0.1.3 wrote the picture alone; a photo of today has a note, if only an empty one.
        export("frame-1.jpg", note = null)
        export("frame-2.jpg", ExportNote(credit = null, source = null))
        export("frame-3.jpg", ExportNote(credit, source = null))
        val kept = createExportFiles().list().associateBy { File(it.path).name }
        assertEquals(
            mapOf("frame-1.jpg" to false, "frame-2.jpg" to true, "frame-3.jpg" to true),
            kept.mapValues { it.value.hasNote },
        )
        assertEquals(credit, kept.getValue("frame-3.jpg").credit)
    }
}
