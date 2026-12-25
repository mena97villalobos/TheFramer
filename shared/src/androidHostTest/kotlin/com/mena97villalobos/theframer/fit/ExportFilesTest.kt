package com.mena97villalobos.theframer.fit

import android.content.Context
import android.content.ContextWrapper
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ArtworkCredit
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
