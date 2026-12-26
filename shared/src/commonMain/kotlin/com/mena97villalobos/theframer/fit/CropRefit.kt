package com.mena97villalobos.theframer.fit

import kotlin.math.ln
import kotlin.math.pow

/** Half of the way a crop can go over the picture. */
private const val MIDDLE = 0.5

/**
 * The crop [made] in [from], the geometry of the same picture with another margin, as this one shows it. Whole stays
 * whole, and what filled the opening fills it here, as close up as it was; in between it keeps its place between the
 * two. One that was zoomed out over the picture's border is as much smaller than the opening here. A crop at an edge of
 * the picture stays at that edge.
 *
 * Nothing is lost for whoever tries one margin after the other: the editor keeps [made] and asks again.
 */
internal fun CropGeometry.refit(made: CropState, from: CropGeometry): CropState = when {
    from.margin == margin -> clamp(made)
    from.showsWhole(made) -> initial()
    else -> refitClamped(from.clamp(made), from)
}

private fun CropGeometry.refitClamped(was: CropState, from: CropGeometry): CropState {
    val zoom = when {
        from.margin == 0 || was.zoom >= from.fillZoom -> fillZoom * (was.zoom / from.fillZoom)
        was.zoom >= from.wholeZoom -> wholeZoom.towards(fillZoom, was.zoom.shareOfWay(from.wholeZoom, from.fillZoom))
        else -> wholeZoom.towards(minZoom, was.zoom.shareOfWay(from.wholeZoom, from.minZoom))
    }.coerceIn(minZoom, maxZoom)
    return clamp(
        CropState(
            zoom = zoom,
            centerX = movedAlong(was.centerX, content.left, content.width, from.cropWidth(was), coverWidth / zoom),
            centerY = movedAlong(was.centerY, content.top, content.height, from.cropHeight(was), coverHeight / zoom),
        ),
    )
}

/**
 * The centre of a crop of [size] on a picture of [length] that begins at [start], as far along the way it can go as
 * the crop of [oldSize] around [oldCenter]. One that has no way to go is in the middle.
 */
private fun movedAlong(oldCenter: Double, start: Int, length: Int, oldSize: Double, size: Double): Double {
    val way = length - oldSize
    val gone = if (way > HAIR) (oldCenter - start - oldSize / 2) / way else MIDDLE
    return start + size / 2 + gone.coerceIn(0.0, 1.0) * (length - size)
}

/** How much of the way from [start] to [end] this zoom has gone, as a pinch feels it. */
private fun Double.shareOfWay(start: Double, end: Double): Double = ln(this / start) / ln(end / start)

/** The zoom that has gone [share] of the way from this one to [end]. */
private fun Double.towards(end: Double, share: Double): Double = this * (end / this).pow(share)
