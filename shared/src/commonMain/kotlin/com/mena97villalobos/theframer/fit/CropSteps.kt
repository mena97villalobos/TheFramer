package com.mena97villalobos.theframer.fit

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** How many pixels of the panel one source pixel may cover, in halves: more than one and a half looks soft. */
private const val SHARP_HALVES = 3

/** A stop nearer than this, in steps, is where the crop is already: stopping there would be a tap that does nothing. */
private const val NEAREST_STOP = 0.002

/** A step goes on to a stop up to so many steps ahead: ending just before it leaves a tap that hardly does anything. */
private const val FARTHEST_STOP = 1.5

/** How near the slider has to come to a stop to hold there, in the logarithm of the zoom: 2 percent. */
private const val HOLD = 0.02

/** The most it holds, as a share of the slider: an arrow key moves it by a hundredth, and has to get away. */
private const val LESS_THAN_A_KEY = 0.009

/**
 * Zooms by [factor] around the middle of the crop. With a margin a step ends where the picture just shows whole or
 * just fills the opening, when it would go past that or almost get there.
 */
internal fun CropGeometry.zoomBy(state: CropState, factor: Double): CropState {
    val ends = if (margin == 0) emptyList() else stops + minZoom + maxZoom
    val stop = ends.map { ln(it / state.zoom) / ln(factor) to it }
        .filter { (steps, _) -> steps in NEAREST_STOP..FARTHEST_STOP }
        .minByOrNull { (steps, _) -> steps }
    return clamp(state.copy(zoom = stop?.second ?: (state.zoom * factor)))
}

/** The zooms at which the look of a picture with a margin changes: it shows whole, or its margins become even. */
private val CropGeometry.stops: List<Double> get() = if (margin == 0) emptyList() else listOf(wholeZoom, fillZoom)

/**
 * How far the zoom at [state] is from the least (0) to the most this picture allows (1). Equal steps look equally
 * large, as they do between two fingers: the way from 1 to 2 is as long as the way from 2 to 4.
 */
internal fun CropGeometry.zoomShare(state: CropState): Float =
    if (canZoom) (ln(state.zoom / minZoom) / ln(maxZoom / minZoom)).toFloat() else 0f

/** [state] zoomed to [share] of what this picture allows; see [zoomShare]. With a margin it holds near the stops. */
internal fun CropGeometry.withZoomShare(state: CropState, share: Float): CropState {
    val zoom = minZoom * (maxZoom / minZoom).pow(share.toDouble())
    // Two stops close to each other each hold their half of the way, and both ends of the slider stay in reach.
    val most = minOf(HOLD, ln(maxZoom / minZoom) * LESS_THAN_A_KEY, ln(fillZoom / wholeZoom) / 2)
    val hold = if (share > 0f && share < 1f) most else 0.0
    return clamp(state.copy(zoom = stops.firstOrNull { abs(ln(zoom / it)) < hold } ?: zoom))
}

/** Whether the picture at [state] has so few source pixels for its size that it may look soft on the TV. */
internal fun CropGeometry.isSoft(state: CropState): Boolean =
    cropWidth(clamp(state)).roundToInt() * SHARP_HALVES < opening.width * 2

/** Whether all of the picture shows at [state], as it does at first with a margin. */
internal fun CropGeometry.showsWhole(state: CropState): Boolean = cropRect(state) == cropRect(initial())

/** Whether the picture fills the opening at [state]: a margin is even all around then. */
internal fun CropGeometry.fillsOpening(state: CropState): Boolean = place(state) == opening

/** [state] zoomed in or out so that the picture just fills the opening. */
internal fun CropGeometry.justFilling(state: CropState): CropState = clamp(state.copy(zoom = fillZoom))
