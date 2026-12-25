package com.mena97villalobos.theframer.kit

import android.graphics.Bitmap
import coil3.Image
import coil3.toBitmap
import com.mena97villalobos.theframer.fit.PixelGrid

internal actual fun pixelsOf(image: Image): PixelGrid? {
    val loaded = image.toBitmap()
    // The image loader keeps pictures in graphics memory, where their pixels cannot be read.
    val inGraphicsMemory = loaded.config == Bitmap.Config.HARDWARE
    val bitmap: Bitmap? = if (inGraphicsMemory) loaded.copy(Bitmap.Config.ARGB_8888, false) else loaded
    return bitmap?.let {
        PixelGrid(it.width, it.height) { part ->
            IntArray(part.width * part.height).also { colours ->
                it.getPixels(colours, 0, part.width, part.left, part.top, part.width, part.height)
            }
        }
    }
}
