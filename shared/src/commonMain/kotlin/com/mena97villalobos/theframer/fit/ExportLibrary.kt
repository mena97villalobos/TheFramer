package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The exported JPEGs on the phone, each with the credit it was made from. */
internal interface ExportFiles {
    /** The newest [EXPORTS_KEPT] exports, newest first. */
    suspend fun list(): List<ExportedImage>

    /** The export whose note [matches], made the newest again; null when none is kept. */
    suspend fun reuse(matches: (ExportNote) -> Boolean): ExportedImage?

    /** Deletes the export at [path] and its credit. */
    suspend fun delete(path: String)
}

/** The platform's exports folder. */
internal expect fun createExportFiles(): ExportFiles

/** The exports the app keeps, for the screens that offer them again. Reads and deletes run in [scope]. */
@Stable
class ExportLibrary internal constructor(
    private val files: ExportFiles,
    private val scope: CoroutineScope,
    private val export: suspend (PictureCrop) -> ExportedImage = ::exportCrop,
) {
    private val mutableExports = MutableStateFlow<List<ExportedImage>>(emptyList())
    private val making = mutableMapOf<PictureCrop, Mutex>()

    /** The kept exports, newest first; call [refresh] after something was exported. */
    val exports: StateFlow<List<ExportedImage>> = mutableExports.asStateFlow()

    init {
        refresh()
    }

    /**
     * The file with [crop], which joins [exports]. Asked for again, today or another day, it is the same file for as
     * long as that is kept: the picture is neither made nor kept twice, and the TV, which knows a picture by its file,
     * shows the one it has.
     */
    internal suspend fun fileFor(crop: PictureCrop): ExportedImage =
        // Saving and then sending at once must not make two either, so the second waits for the first one's file. The
        // editor knows where the crop is more exactly than the file shows it: that alone does not make it another one.
        making.getOrPut(crop.copy(state = null)) { Mutex() }.withLock {
            (keptFile { it.shows(crop) } ?: export(crop)).also { reload() }
        }

    /** The kept file of [artwork] as it is sent when nobody adjusts it, found without opening the picture. */
    internal suspend fun defaultFileOf(artwork: ImageSource.Remote): ExportedImage? =
        keptFile { it.isDefaultOf(artwork) }?.also { reload() }

    private suspend fun keptFile(matches: (ExportNote) -> Boolean): ExportedImage? =
        catchingFailure { files.reuse(matches) }.getOrNull()

    /** Reads the folder again. */
    fun refresh() {
        scope.launch { reload() }
    }

    /** Runs [work], which exports a picture, to its end even when its screen is gone, then reads the folder again. */
    fun keepGoing(work: suspend () -> Unit) {
        scope.launch {
            work()
            reload()
        }
    }

    /** Deletes [export] from the phone. */
    fun delete(export: ExportedImage) {
        scope.launch {
            catchingFailure { files.delete(export.path) }
            reload()
        }
    }

    private suspend fun reload() {
        catchingFailure { files.list() }.onSuccess { mutableExports.value = it }
    }
}
