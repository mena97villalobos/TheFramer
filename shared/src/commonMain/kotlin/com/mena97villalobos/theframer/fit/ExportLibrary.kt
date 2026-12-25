package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The exported JPEGs on the phone, each with the credit it was made from. */
internal interface ExportFiles {
    /** The newest [EXPORTS_KEPT] exports, newest first. */
    suspend fun list(): List<ExportedImage>

    /** Deletes the export at [path] and its credit. */
    suspend fun delete(path: String)
}

/** The platform's exports folder. */
internal expect fun createExportFiles(): ExportFiles

/** The exports the app keeps, for the screens that offer them again. Reads and deletes run in [scope]. */
@Stable
class ExportLibrary internal constructor(private val files: ExportFiles, private val scope: CoroutineScope) {
    private val mutableExports = MutableStateFlow<List<ExportedImage>>(emptyList())

    /** The kept exports, newest first; call [refresh] after something was exported. */
    val exports: StateFlow<List<ExportedImage>> = mutableExports.asStateFlow()

    init {
        refresh()
    }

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
