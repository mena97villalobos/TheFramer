package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource

/** Opens [source] and exports its default crop: what "Send to TV" sends when the picture was not adjusted. */
internal suspend fun exportDefault(source: ImageSource): ExportedImage {
    val image = loadImage(source)
    return exportCrop(image, image.geometry.cropRect(image.geometry.initial()))
}
