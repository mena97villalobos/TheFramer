package com.mena97villalobos.theframer.fit

import android.content.ContentResolver
import android.net.Uri
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val EXPORT_DIR = "exports"
private const val JPEG_EXTENSION = "jpg"
private const val NOTE_EXTENSION = "json"

/** The folder the exports are written to; created on first use. */
internal fun exportsDir(): File = File(AndroidAppContext.get().filesDir, EXPORT_DIR).apply { mkdirs() }

/** The exported JPEGs in this folder, without the notes beside them and the files still being written. */
private fun File.exportedJpegs(): List<StoredFile> =
    storedFiles().filter { it.name.substringAfterLast('.') == JPEG_EXTENSION }

private fun File.noteFile(): File = File(parentFile, "$nameWithoutExtension.$NOTE_EXTENSION")

/** Keeps [note] beside the export [jpeg], so the picture has its title and can be adjusted when it is offered again. */
internal fun writeNote(jpeg: File, note: ExportNote) {
    // The export itself is what matters: a note that cannot be written is only a missing title later.
    catchingFailure { jpeg.noteFile().writeText(note.encode()) }
}

private fun readNote(jpeg: File): ExportNote =
    ExportNote.decode(catchingFailure { jpeg.noteFile().readText() }.getOrDefault(""))

/** Deletes all but the newest [keep] exports, notes included, and what an export that never finished left behind. */
internal fun pruneExports(keep: Int = EXPORTS_KEPT) {
    val dir = exportsDir()
    filesBeyondNewest(dir.exportedJpegs(), keep).forEach { deleteExport(File(dir, it.name)) }
    val parts = dir.storedFiles().filter { it.name.endsWith(PART_SUFFIX) }
    filesOlderThan(parts, System.currentTimeMillis(), PART_MAX_AGE_MILLIS).forEach { File(dir, it.name).delete() }
}

private fun deleteExport(jpeg: File) {
    jpeg.noteFile().delete()
    jpeg.delete()
}

/** The export [file] with what its [note] says. */
internal fun exportedImage(file: File, note: ExportNote): ExportedImage = ExportedImage(
    path = file.absolutePath,
    width = FramePanel.WIDTH,
    height = FramePanel.HEIGHT,
    sizeBytes = file.length(),
    credit = note.credit,
    savedAtMillis = file.lastModified(),
    source = note.source,
    adjustment = note.part?.encode(),
)

private object AndroidExportFiles : ExportFiles {
    override suspend fun list(): List<ExportedImage> = withContext(Dispatchers.IO) {
        val dir = exportsDir()
        newestFiles(dir.exportedJpegs(), EXPORTS_KEPT).map { stored ->
            val file = File(dir, stored.name)
            val note = readNote(file)
            exportedImage(file, note.copy(source = note.source?.takeIf { it.opensAgain() }))
                .copy(hasNote = file.noteFile().isFile)
        }
    }

    override suspend fun reuse(matches: (ExportNote) -> Boolean): ExportedImage? = withContext(Dispatchers.IO) {
        val dir = exportsDir()
        val kept = newestFiles(dir.exportedJpegs(), EXPORTS_KEPT).map { File(dir, it.name) }
        kept.firstOrNull { matches(readNote(it)) }?.let { file ->
            // Otherwise the next export could push it out right after it was sent.
            file.setLastModified(System.currentTimeMillis())
            exportedImage(file, readNote(file))
        }
    }

    override suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        val file = File(path)
        // Only files of ours: the path comes back from saved state.
        if (file.parentFile == exportsDir()) deleteExport(file)
    }
}

/** Whether this picture can still be asked for: a museum's always, a photo while the phone lets the app read it. */
private fun ImageSource.opensAgain(): Boolean = when (this) {
    is ImageSource.Remote -> true

    is ImageSource.Local -> {
        val address = Uri.parse(uri)
        when (address.scheme) {
            ContentResolver.SCHEME_FILE -> address.path?.let { File(it).isFile } == true
            else -> resolver.persistedUriPermissions.any { it.uri == address && it.isReadPermission }
        }
    }
}

internal actual fun createExportFiles(): ExportFiles = AndroidExportFiles
