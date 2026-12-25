package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ImageSource

/**
 * Which rule chooses the default crop. Raise it when that changes, for example when borders are found differently: what
 * was exported by the old rule is then not taken for the new default.
 */
internal const val DEFAULT_CROP_RULE = 1

/**
 * Opens [source] and gives its default crop, the largest one inside any border the picture was photographed with: what
 * "Send to TV" sends when the picture was not adjusted.
 */
internal suspend fun defaultCropOf(source: ImageSource): PictureCrop {
    val image = loadImage(source)
    return PictureCrop(image.original, image.geometry.cropRect(image.geometry.initial()), isDefault = true)
}
