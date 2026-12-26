package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.FramePanel
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Less than this, in pixels or in shares of a zoom, is only rounding in the last places. */
internal const val HAIR = 1e-6

/** A rectangle in whole pixels, of a picture or of the panel: [left], [top] and a [width] by [height] size. */
@Serializable
internal data class PixelRect(val left: Int, val top: Int, val width: Int, val height: Int) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height

    /** This part of a picture of [fromWidth] by [fromHeight] pixels in a copy of [toWidth] by [toHeight]. */
    fun scaledTo(toWidth: Int, toHeight: Int, fromWidth: Int, fromHeight: Int): PixelRect {
        val scaledLeft = (left.toLong() * toWidth / fromWidth).toInt().coerceIn(0, toWidth - 1)
        val scaledTop = (top.toLong() * toHeight / fromHeight).toInt().coerceIn(0, toHeight - 1)
        val scaledRight = (right.toLong() * toWidth / fromWidth).toInt().coerceIn(scaledLeft + 1, toWidth)
        val scaledBottom = (bottom.toLong() * toHeight / fromHeight).toInt().coerceIn(scaledTop + 1, toHeight)
        return PixelRect(scaledLeft, scaledTop, scaledRight - scaledLeft, scaledBottom - scaledTop)
    }
}

/**
 * Where the crop sits: [zoom] times the cover crop (1.0 is the largest crop of the image in the shape of the opening)
 * and the crop's centre, [centerX] and [centerY], in source pixels of the EXIF-oriented image. Below 1.0, which only a
 * margin allows, the picture is smaller than its opening.
 */
@Serializable
internal data class CropState(val zoom: Double, val centerX: Double, val centerY: Double) {
    /** Whether this is where [other] is, but for rounding. */
    fun isAt(other: CropState): Boolean =
        abs(zoom / other.zoom - 1) < HAIR && abs(centerX - other.centerX) < HAIR && abs(centerY - other.centerY) < HAIR
}

/** A part of an image, whose edges may lie between two pixels. */
private class Area(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top
}

/**
 * The crop geometry for an image of [imageWidth] by [imageHeight] oriented pixels on the Frame's 16:9 panel. The
 * picture goes into the [opening]: the whole panel, or what a [margin] of so many panel pixels on every side leaves.
 *
 * Without a margin the crop has the panel's aspect and always lies inside the image, so the picture covers the panel.
 * At zoom 1 it is the cover crop, the largest such rectangle. Zooming in shrinks it, down to the max zoom: [MAX_ZOOM]
 * times the cover crop, or a crop [MIN_CROP_WIDTH] source pixels wide, whichever comes first, and never below zoom 1 (a
 * picture whose cover crop is already narrower than [MIN_CROP_WIDTH] cannot be zoomed at all).
 *
 * With a margin one can also zoom out, until the opening spans all of the picture. The picture then lies in the middle
 * of it, and the margin is wider on the sides it does not reach.
 *
 * The crop starts inside [content], the part of the image without the border it was photographed with; zooming out from
 * there shows the border again.
 */
internal class CropGeometry(
    val imageWidth: Int,
    val imageHeight: Int,
    val content: PixelRect = PixelRect(0, 0, imageWidth, imageHeight),
    val margin: Int = 0,
) {
    init {
        require(imageWidth > 0 && imageHeight > 0) { "Image size must be positive: $imageWidth x $imageHeight" }
        require(margin >= 0 && 2 * margin < FramePanel.HEIGHT) { "A margin of $margin leaves no room for a picture" }
    }

    /** The part of the panel, in its pixels, that the picture can fill. */
    val opening: PixelRect =
        PixelRect(margin, margin, FramePanel.WIDTH - 2 * margin, FramePanel.HEIGHT - 2 * margin)

    private val aspect: Double = opening.width.toDouble() / opening.height
    private val image = Area(0.0, 0.0, imageWidth.toDouble(), imageHeight.toDouble())
    private val hasBorder = content != PixelRect(0, 0, imageWidth, imageHeight)

    /**
     * Less room than this to move the crop in is none. Without a margin even rounding counts as room, as it always has:
     * kept exports are recognised by the crop, and it must not move by a pixel.
     */
    private val noRoom = if (margin == 0) 0.0 else HAIR

    /** Width in source pixels of the cover crop. */
    val coverWidth: Double = min(imageWidth.toDouble(), imageHeight * aspect)

    /** Height in source pixels of the cover crop. */
    val coverHeight: Double = coverWidth / aspect

    /** How many source pixels the opening spans across when [content] just fills it, and when all of it just fits. */
    private val filling: Double = min(content.width.toDouble(), content.height * aspect)
    private val holding: Double = max(content.width.toDouble(), content.height * aspect)

    /** The most it spans with a margin: all of the image, and some more than [holding] whenever there is a border. */
    private val widest: Double = max(imageWidth.toDouble(), imageHeight * aspect)
        .let { if (hasBorder) max(it, holding * ROOM_FOR_A_BORDER) else it }

    /** The smallest zoom allowed: 1, or with a margin the one that shows all of the image. */
    val minZoom: Double = if (margin == 0) 1.0 else coverWidth / widest

    /** The largest zoom allowed for this image: at least 1, and with a margin at least enough to fill the opening. */
    val maxZoom: Double = max(1.0, min(MAX_ZOOM, coverWidth / MIN_CROP_WIDTH))
        .let { if (margin == 0) it else max(it, coverWidth / filling) }

    /** Whether the image has enough pixels to zoom at all. */
    val canZoom: Boolean = maxZoom > minZoom

    /** The zoom of [initial]. With a margin, the closest that still shows all of [content]. */
    val wholeZoom: Double = initial().zoom

    /** The zoom from which on [content] fills the opening, so that a margin is even all around. */
    val fillZoom: Double = if (margin == 0) wholeZoom else coverWidth / filling

    /**
     * The crop a picture starts with. Without a margin, the largest crop inside [content], centred there: zoom 1, or a
     * little more to leave a border out. With one, all of [content].
     */
    fun initial(): CropState = clamp(
        CropState(
            zoom = coverWidth / (if (margin == 0) filling else holding),
            centerX = content.left + content.width / 2.0,
            centerY = content.top + content.height / 2.0,
        ),
    )

    /** What the opening spans across at [state], in source pixels: with a margin, maybe more than the image has. */
    fun cropWidth(state: CropState): Double = coverWidth / state.zoom

    /** What the opening spans downwards at [state], in source pixels. */
    fun cropHeight(state: CropState): Double = coverHeight / state.zoom

    /** Where in source pixels the left edge of the opening lies at [state]. */
    fun cropLeft(state: CropState): Double = state.centerX - cropWidth(state) / 2

    /** Where in source pixels the top edge of the opening lies at [state]. */
    fun cropTop(state: CropState): Double = state.centerY - cropHeight(state) / 2

    /**
     * [state] with the zoom limited to [minZoom]..[maxZoom] and the crop moved back inside the image. On an axis where
     * the opening spans more than there is of the picture, the picture lies in the middle.
     */
    fun clamp(state: CropState): CropState {
        val zoom = state.zoom.coerceIn(minZoom, maxZoom)
        val halfWidth = coverWidth / zoom / 2
        val halfHeight = coverHeight / zoom / 2
        val area = areaAt(zoom)
        return CropState(
            zoom = zoom,
            centerX = state.centerX.coerceInSpan(area.left + halfWidth, area.right - halfWidth, noRoom),
            centerY = state.centerY.coerceInSpan(area.top + halfHeight, area.bottom - halfHeight, noRoom),
        )
    }

    /**
     * What may show of the image at [zoom]. Without a margin that is all of it. With one it is [content], and zooming
     * out from where that shows whole brings the border back bit by bit.
     */
    private fun areaAt(zoom: Double): Area {
        if (margin == 0) return image
        val span = coverWidth / zoom
        val back = if (hasBorder && span > holding) min(1.0, (span - holding) / (widest - holding)) else 0.0
        return Area(
            left = content.left * (1 - back),
            top = content.top * (1 - back),
            right = content.right + back * (imageWidth - content.right),
            bottom = content.bottom + back * (imageHeight - content.bottom),
        )
    }

    /**
     * What shows of the image at [state], in whole source pixels. Where it fills the opening it has the aspect of that
     * to within one pixel of rounding: the width is rounded first and the height derived from it.
     */
    fun cropRect(state: CropState): PixelRect {
        val clamped = clamp(state)
        val area = areaAt(clamped.zoom)
        val span = cropWidth(clamped)
        val width = min(span, area.width).roundToInt().coerceIn(1, imageWidth)
        val tall = if (span <= area.width) width / aspect else cropHeight(clamped)
        val height = min(tall, area.height).roundToInt().coerceIn(1, imageHeight)
        val left = (clamped.centerX - width / 2.0).roundToInt().coerceIn(0, imageWidth - width)
        val top = (clamped.centerY - height / 2.0).roundToInt().coerceIn(0, imageHeight - height)
        return PixelRect(left, top, width, height)
    }

    /** Where on the panel [cropRect] goes: into all of the [opening], or its middle where the picture is smaller. */
    fun place(state: CropState): PixelRect {
        val clamped = clamp(state)
        val area = areaAt(clamped.zoom)
        // From what the opening spans, not from the crop: rounded to source pixels, that can miss the edge by some.
        val width = opening.width.evenShare(area.width / cropWidth(clamped))
        val height = opening.height.evenShare(area.height / cropHeight(clamped))
        return PixelRect(
            left = opening.left + (opening.width - width) / 2,
            top = opening.top + (opening.height - height) / 2,
            width = width,
            height = height,
        )
    }

    internal companion object {
        /** Zoom limit as a multiple of the cover crop. */
        const val MAX_ZOOM = 8.0

        /** The narrowest crop, in source pixels, zooming may reach. */
        const val MIN_CROP_WIDTH = 480.0

        /** With a border, how much further than to all of [content] one can zoom out at least, to bring it back. */
        private const val ROOM_FOR_A_BORDER = 1.05
    }
}

/** Like coerceIn, but a span shorter than [least], or whose ends cross (the crop is larger), gives its middle. */
private fun Double.coerceInSpan(low: Double, high: Double, least: Double): Double =
    if (high - low < least) (low + high) / 2 else coerceIn(low, high)

/** [share] of this length, at most all of it, in an even number of pixels: what is left makes two equal margins. */
private fun Int.evenShare(share: Double): Int = 2 * (this / 2 * min(1.0, share)).roundToInt().coerceAtLeast(1)
