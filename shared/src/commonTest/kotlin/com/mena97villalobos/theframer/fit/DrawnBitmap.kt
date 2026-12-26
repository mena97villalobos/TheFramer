package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces

/** [drawn] as a bitmap: the tests have no graphics. */
internal class DrawnBitmap(private val drawn: PixelGrid) : ImageBitmap {
    override val width: Int get() = drawn.width
    override val height: Int get() = drawn.height
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha: Boolean = false
    override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888

    override fun readPixels(
        buffer: IntArray,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
        bufferOffset: Int,
        stride: Int,
    ) {
        drawn.read(PixelRect(startX, startY, width, height)).copyInto(buffer)
    }

    override fun prepareToDraw() = Unit
}

/** A bitmap of one [level] of grey, which has no border. */
internal fun plainBitmap(width: Int, height: Int, level: Int = 119): ImageBitmap =
    DrawnBitmap(picture(width, height) { _, _ -> grey(level) })
