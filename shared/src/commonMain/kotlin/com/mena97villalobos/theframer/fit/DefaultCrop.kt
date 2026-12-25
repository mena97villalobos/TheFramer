package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ImageSource

/**
 * Opens [source] and gives its default crop, the largest one inside any border the picture was photographed with: what
 * "Send to TV" sends when the picture was not adjusted.
 */
internal suspend fun defaultCropOf(source: ImageSource): PictureCrop {
    val image = loadImage(source)
    return PictureCrop(image.original, image.geometry.cropRect(image.geometry.initial()))
}
