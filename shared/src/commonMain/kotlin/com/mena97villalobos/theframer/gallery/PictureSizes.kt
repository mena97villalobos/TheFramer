package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.FramePanel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How long the long side of the picture for the TV is asked for, where a server can choose. */
internal const val PANEL_LONG_SIDE = FramePanel.WIDTH

/** How wide a grid tile's picture is asked for: a tile is about 500 px wide on the phone. */
internal const val THUMBNAIL_WIDTH = 600

/** How wide the picture on an artwork's own screen is asked for: the phone is 1080 px wide. */
internal const val PREVIEW_WIDTH = 1200

/** The narrowest crop worth a place on the wall: the TV enlarges it three times. */
private const val MIN_CROP_WIDTH = 1280

/**
 * Whether this picture has enough pixels once it is cropped to the TV's shape. A scroll of 3400 x 79 px has not, for
 * all its width. One of unknown size gets the benefit of the doubt.
 */
internal val Artwork.isSharpEnough: Boolean
    get() = width == 0 || min(width, height * FramePanel.WIDTH / FramePanel.HEIGHT) >= MIN_CROP_WIDTH

/** A picture's size in pixels; 0 x 0 when it is not known. */
internal data class PixelSize(val width: Int = 0, val height: Int = 0) {
    /** This size as a server sends it that fits a picture into a square of [box] and never enlarges it. */
    fun fittedInto(box: Int): PixelSize {
        val longSide = max(width, height)
        if (longSide <= box) return this
        val scale = box.toDouble() / longSide
        return PixelSize((width * scale).roundToInt(), (height * scale).roundToInt())
    }
}
