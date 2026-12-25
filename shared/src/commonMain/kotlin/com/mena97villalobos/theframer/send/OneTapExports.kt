package com.mena97villalobos.theframer.send

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.exportDefault

/**
 * The files that one-tap sends made since the app started. Sending the same artwork again uses the same file, so it is
 * neither made nor kept twice, and the TV shows the one it has: it knows a picture by its file.
 */
@Stable
class OneTapExports internal constructor(
    private val library: ExportLibrary,
    private val export: suspend (ImageSource) -> ExportedImage = ::exportDefault,
) {
    private val made = mutableMapOf<ImageSource, ExportedImage>()

    /** The default crop of [source] as a file, which joins the kept exports. */
    suspend fun fileFor(source: ImageSource): ExportedImage {
        // Only while it is still kept: the user can delete it, and the oldest make room for new ones.
        val known = made[source]?.takeIf { file -> library.exports.value.any { it.path == file.path } }
        return known ?: export(source).also {
            made[source] = it
            library.refresh()
        }
    }
}
