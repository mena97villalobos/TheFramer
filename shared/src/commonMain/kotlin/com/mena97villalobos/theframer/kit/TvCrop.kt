package com.mena97villalobos.theframer.kit

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.unit.IntOffset
import coil3.Image
import com.mena97villalobos.theframer.fit.CropGeometry
import com.mena97villalobos.theframer.fit.PixelGrid
import com.mena97villalobos.theframer.fit.PixelRect
import com.mena97villalobos.theframer.fit.contentInsideBorders
import kotlin.math.roundToInt

private const val PERCENT = 100

/** How much larger than the copy at hand the crop is worked out: the geometry stops zooming at 480 pixels. */
private const val SHEET = 16

/** The part of a picture that fills the TV, as shares of the picture's own width and height. */
internal data class TvCrop(val left: Float, val top: Float, val width: Float, val height: Float) {
    /** How much of the picture that is. */
    val percent: Int get() = (width * height * PERCENT).roundToInt()

    /** Makes the picture so large that this part has the size of the space... */
    val scale: ContentScale = object : ContentScale {
        override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor = ScaleFactor(
            scaleX = dstSize.width / (width * srcSize.width),
            scaleY = dstSize.height / (height * srcSize.height),
        )
    }

    /** ...and moves it so that this part lies there. */
    val alignment: Alignment = Alignment { size, _, _ ->
        IntOffset(-(left * size.width).roundToInt(), -(top * size.height).roundToInt())
    }
}

/**
 * The crop a picture of [width] by [height] is sent with when nobody adjusts it, by the editor's own rules: the
 * largest one, in the middle of [content].
 */
internal fun tvCrop(width: Int, height: Int, content: PixelRect = PixelRect(0, 0, width, height)): TvCrop {
    val sheetWidth = width * SHEET
    val sheetHeight = height * SHEET
    val geometry = CropGeometry(sheetWidth, sheetHeight, content.scaledTo(sheetWidth, sheetHeight, width, height))
    val crop = geometry.cropRect(geometry.initial())
    return TvCrop(
        left = crop.left.toFloat() / sheetWidth,
        top = crop.top.toFloat() / sheetHeight,
        width = crop.width.toFloat() / sheetWidth,
        height = crop.height.toFloat() / sheetHeight,
    )
}

/** [tvCrop] inside the border [picture] was photographed with, if it has one. */
internal fun tvCrop(picture: PixelGrid): TvCrop =
    tvCrop(picture.width, picture.height, contentInsideBorders(picture))

/** The pixels of a loaded [image], or null when they cannot be read. */
internal expect fun pixelsOf(image: Image): PixelGrid?
