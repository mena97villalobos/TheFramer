package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.FramePanel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A rectangle in whole source pixels: [left], [top] and a [width] by [height] size. */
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
 * Where the crop sits: [zoom] times the cover crop (1.0 fills the frame with the largest crop the image allows) and the
 * crop's centre, [centerX] and [centerY], in source pixels of the EXIF-oriented image.
 */
internal data class CropState(val zoom: Double, val centerX: Double, val centerY: Double)

/**
 * The crop geometry for an image of [imageWidth] by [imageHeight] oriented pixels fitted to a frame of
 * [aspectWidth]:[aspectHeight] (the Frame's 16:9 panel by default).
 *
 * The crop always has the frame's aspect and always lies inside the image, so the frame never shows a margin. At zoom 1
 * it is the cover crop, the largest such rectangle. Zooming in shrinks it, down to the max zoom: [MAX_ZOOM] times the
 * cover crop, or a crop [MIN_CROP_WIDTH] source pixels wide, whichever comes first, and never below zoom 1 (a picture
 * whose cover crop is already narrower than [MIN_CROP_WIDTH] cannot be zoomed at all).
 *
 * The crop starts inside [content], the part of the image without the border it was photographed with; zooming out from
 * there shows the border again.
 *
 * Gesture inputs are in frame pixels: the on-screen frame is `frameWidth` pixels wide, and one frame pixel covers
 * `cropWidth / frameWidth` source pixels.
 */
internal class CropGeometry(
    val imageWidth: Int,
    val imageHeight: Int,
    private val content: PixelRect = PixelRect(0, 0, imageWidth, imageHeight),
    private val aspectWidth: Int = FramePanel.WIDTH,
    private val aspectHeight: Int = FramePanel.HEIGHT,
) {
    init {
        require(imageWidth > 0 && imageHeight > 0) { "Image size must be positive: $imageWidth x $imageHeight" }
        require(aspectWidth > 0 && aspectHeight > 0) { "Aspect must be positive: $aspectWidth:$aspectHeight" }
    }

    private val aspect: Double = aspectWidth.toDouble() / aspectHeight

    /** Width in source pixels of the cover crop. */
    val coverWidth: Double = min(imageWidth.toDouble(), imageHeight * aspect)

    /** Height in source pixels of the cover crop. */
    val coverHeight: Double = coverWidth / aspect

    /** The largest zoom allowed for this image; at least 1. */
    val maxZoom: Double = max(1.0, min(MAX_ZOOM, coverWidth / MIN_CROP_WIDTH))

    /** The largest crop inside [content], centred there: zoom 1, or a little more to leave a border out. */
    fun initial(): CropState = clamp(
        CropState(
            zoom = coverWidth / min(content.width.toDouble(), content.height * aspect),
            centerX = content.left + content.width / 2.0,
            centerY = content.top + content.height / 2.0,
        ),
    )

    /** Crop width in source pixels at [state]. */
    fun cropWidth(state: CropState): Double = coverWidth / state.zoom

    /** Crop height in source pixels at [state]. */
    fun cropHeight(state: CropState): Double = coverHeight / state.zoom

    /** Left edge in source pixels of the crop at [state]. */
    fun cropLeft(state: CropState): Double = state.centerX - cropWidth(state) / 2

    /** Top edge in source pixels of the crop at [state]. */
    fun cropTop(state: CropState): Double = state.centerY - cropHeight(state) / 2

    /** [state] with the zoom limited to 1..[maxZoom] and the crop moved back inside the image. */
    fun clamp(state: CropState): CropState {
        val zoom = state.zoom.coerceIn(1.0, maxZoom)
        val halfWidth = coverWidth / zoom / 2
        val halfHeight = coverHeight / zoom / 2
        return CropState(
            zoom = zoom,
            centerX = state.centerX.coerceInSpan(halfWidth, imageWidth - halfWidth),
            centerY = state.centerY.coerceInSpan(halfHeight, imageHeight - halfHeight),
        )
    }

    /** Moves the picture with a drag of ([dx], [dy]) frame pixels: the picture follows the finger. */
    fun pan(state: CropState, dx: Double, dy: Double, frameWidth: Double): CropState {
        if (frameWidth <= 0.0) return state
        val sourcePerFrame = cropWidth(state) / frameWidth
        val moved = state.copy(
            centerX = state.centerX - dx * sourcePerFrame,
            centerY = state.centerY - dy * sourcePerFrame,
        )
        return clamp(moved)
    }

    /**
     * Zooms by [factor] keeping the source point under the frame point ([focalX], [focalY]) where it is, as far as the
     * clamping allows.
     */
    fun zoomAround(state: CropState, factor: Double, focalX: Double, focalY: Double, frameWidth: Double): CropState {
        if (frameWidth <= 0.0 || factor <= 0.0 || factor.isNaN()) return state
        val oldPerFrame = cropWidth(state) / frameWidth
        val sourceX = cropLeft(state) + focalX * oldPerFrame
        val sourceY = cropTop(state) + focalY * oldPerFrame
        val zoom = (state.zoom * factor).coerceIn(1.0, maxZoom)
        val newWidth = coverWidth / zoom
        val newHeight = coverHeight / zoom
        val newPerFrame = newWidth / frameWidth
        val left = sourceX - focalX * newPerFrame
        val top = sourceY - focalY * newPerFrame
        return clamp(CropState(zoom = zoom, centerX = left + newWidth / 2, centerY = top + newHeight / 2))
    }

    /** One step of a pinch-and-drag gesture: zoom around [centroidX], [centroidY], then pan by [panX], [panY]. */
    fun transform(
        state: CropState,
        centroidX: Double,
        centroidY: Double,
        panX: Double,
        panY: Double,
        factor: Double,
        frameWidth: Double,
    ): CropState = pan(zoomAround(state, factor, centroidX, centroidY, frameWidth), panX, panY, frameWidth)

    /**
     * The crop at [state] in whole source pixels: inside the image and of the frame's aspect to within one pixel of
     * rounding. The width is rounded first and the height derived from it.
     */
    fun cropRect(state: CropState): PixelRect {
        val clamped = clamp(state)
        val width = cropWidth(clamped).roundToInt().coerceIn(1, imageWidth)
        val height = (width / aspect).roundToInt().coerceIn(1, imageHeight)
        val left = (clamped.centerX - width / 2.0).roundToInt().coerceIn(0, imageWidth - width)
        val top = (clamped.centerY - height / 2.0).roundToInt().coerceIn(0, imageHeight - height)
        return PixelRect(left, top, width, height)
    }

    /** True when the crop at [state] has fewer source pixels than the panel, so the export scales it up. */
    fun isUpscaled(state: CropState): Boolean = cropRect(state).width < FramePanel.WIDTH

    internal companion object {
        /** Zoom limit as a multiple of the cover crop. */
        const val MAX_ZOOM = 8.0

        /** The narrowest crop, in source pixels, zooming may reach. */
        const val MIN_CROP_WIDTH = 480.0
    }
}

/** Like coerceIn, but a span whose ends cross (the crop is as large as the image) gives its middle. */
private fun Double.coerceInSpan(low: Double, high: Double): Double =
    if (low > high) (low + high) / 2 else coerceIn(low, high)
