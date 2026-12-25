package com.mena97villalobos.theframer.fit

import kotlin.math.ln
import kotlin.math.pow

/** Below this many source pixels across, the panel shows each one more than half again as large. */
private const val SHARP_CROP_WIDTH = 2560

/** Zooms by [factor] around the middle of the crop. */
internal fun CropGeometry.zoomBy(state: CropState, factor: Double): CropState =
    clamp(state.copy(zoom = state.zoom * factor))

/** Moves the crop over the picture by [across] times its width and [down] times its height. */
internal fun CropGeometry.move(state: CropState, across: Double, down: Double): CropState = clamp(
    state.copy(
        centerX = state.centerX + across * cropWidth(state),
        centerY = state.centerY + down * cropHeight(state),
    ),
)

/**
 * How far the zoom at [state] is from none (0) to the most this picture allows (1). Equal steps look equally large, as
 * they do between two fingers: the way from 1 to 2 is as long as the way from 2 to 4.
 */
internal fun CropGeometry.zoomShare(state: CropState): Float =
    if (canZoom) (ln(state.zoom) / ln(maxZoom)).toFloat() else 0f

/** [state] zoomed to [share] of what this picture allows; see [zoomShare]. */
internal fun CropGeometry.withZoomShare(state: CropState, share: Float): CropState =
    clamp(state.copy(zoom = maxZoom.pow(share.toDouble())))

/** Whether the crop at [state] has so few source pixels that the picture may look soft on the TV. */
internal fun CropGeometry.isSoft(state: CropState): Boolean = cropRect(state).width < SHARP_CROP_WIDTH
