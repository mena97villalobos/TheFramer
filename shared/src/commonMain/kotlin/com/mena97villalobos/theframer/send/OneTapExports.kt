package com.mena97villalobos.theframer.send

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.PictureCrop
import com.mena97villalobos.theframer.fit.defaultCropOf

/** What "Send to TV" sends of an artwork nobody adjusted. */
@Stable
class OneTapExports internal constructor(
    private val library: ExportLibrary,
    private val defaultCrop: suspend (ImageSource) -> PictureCrop = ::defaultCropOf,
) {
    /** The default crop of [artwork] as a file. While the file is kept, the picture is not even opened again. */
    suspend fun fileFor(artwork: ImageSource.Remote): ExportedImage =
        library.defaultFileOf(artwork) ?: library.fileFor(defaultCrop(artwork))
}
