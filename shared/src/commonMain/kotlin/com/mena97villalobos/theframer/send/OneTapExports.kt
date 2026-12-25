package com.mena97villalobos.theframer.send

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.PictureCrop
import com.mena97villalobos.theframer.fit.defaultCropOf

/**
 * What "Send to TV" sends of an artwork nobody adjusted. Its default crop is remembered since the app started, so that
 * sending it again does not open the picture again; [library] keeps the file.
 */
@Stable
class OneTapExports internal constructor(
    private val library: ExportLibrary,
    private val defaultCrop: suspend (ImageSource) -> PictureCrop = ::defaultCropOf,
) {
    private val crops = mutableMapOf<ImageSource, PictureCrop>()

    /** The default crop of [source] as a file, which joins the kept exports. */
    suspend fun fileFor(source: ImageSource): ExportedImage =
        library.fileFor(crops.getOrPut(source) { defaultCrop(source) })
}
