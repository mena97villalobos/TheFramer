package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

private const val EXPORT_DIR = "exports"
private const val JPEG_EXTENSION = "jpg"
private const val CREDIT_EXTENSION = "json"
private val creditJson = Json { ignoreUnknownKeys = true }

/** The folder the exports are written to; created on first use. */
internal fun exportsDir(): File = File(AndroidAppContext.get().filesDir, EXPORT_DIR).apply { mkdirs() }

/** The exported JPEGs in this folder, without the credit files beside them. */
private fun File.exportedJpegs(): List<StoredFile> =
    storedFiles().filter { it.name.substringAfterLast('.') == JPEG_EXTENSION }

private fun File.creditFile(): File = File(parentFile, "$nameWithoutExtension.$CREDIT_EXTENSION")

/** Keeps [credit] beside the export [jpeg], so the picture still has its title when it is offered again. */
internal fun writeCredit(jpeg: File, credit: ArtworkCredit?) {
    if (credit == null) return
    // The export itself is what matters: a credit that cannot be written is only a missing title later.
    catchingFailure { jpeg.creditFile().writeText(creditJson.encodeToString(credit)) }
}

private fun readCredit(jpeg: File): ArtworkCredit? = jpeg.creditFile().takeIf { it.isFile }?.let { file ->
    catchingFailure { creditJson.decodeFromString<ArtworkCredit>(file.readText()) }.getOrNull()
}

/** Deletes all but the newest [keep] exports, credits included. */
internal fun pruneExports(keep: Int = EXPORTS_KEPT) {
    val dir = exportsDir()
    filesBeyondNewest(dir.exportedJpegs(), keep).forEach { deleteExport(File(dir, it.name)) }
}

private fun deleteExport(jpeg: File) {
    jpeg.creditFile().delete()
    jpeg.delete()
}

private object AndroidExportFiles : ExportFiles {
    override suspend fun list(): List<ExportedImage> = withContext(Dispatchers.IO) {
        val dir = exportsDir()
        newestFiles(dir.exportedJpegs(), EXPORTS_KEPT).map { stored ->
            val file = File(dir, stored.name)
            ExportedImage(
                path = file.absolutePath,
                width = FramePanel.WIDTH,
                height = FramePanel.HEIGHT,
                sizeBytes = file.length(),
                credit = readCredit(file),
                savedAtMillis = stored.modifiedMillis,
            )
        }
    }

    override suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        val file = File(path)
        // Only files of ours: the path comes back from saved state.
        if (file.parentFile == exportsDir()) deleteExport(file)
    }
}

internal actual fun createExportFiles(): ExportFiles = AndroidExportFiles
