package com.mena97villalobos.theframer.fit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/*
 * What fingers do to the crop. Gesture inputs are in screen pixels: the opening is `openingWidth` of them wide, so that
 * one covers `cropWidth / openingWidth` source pixels.
 */

/** Moves the picture with a drag of ([dx], [dy]) screen pixels: the picture follows the finger. */
internal fun CropGeometry.pan(state: CropState, dx: Double, dy: Double, openingWidth: Double): CropState {
    if (openingWidth <= 0.0) return state
    val sourcePerScreen = cropWidth(state) / openingWidth
    val moved = state.copy(
        centerX = state.centerX - dx * sourcePerScreen,
        centerY = state.centerY - dy * sourcePerScreen,
    )
    return clamp(moved)
}

/**
 * Zooms by [factor] keeping the source point under the point ([focalX], [focalY]) of the opening where it is, as far as
 * the clamping allows.
 */
internal fun CropGeometry.zoomAround(
    state: CropState,
    factor: Double,
    focalX: Double,
    focalY: Double,
    openingWidth: Double,
): CropState {
    if (openingWidth <= 0.0 || factor <= 0.0 || factor.isNaN()) return state
    val oldPerScreen = cropWidth(state) / openingWidth
    val sourceX = cropLeft(state) + focalX * oldPerScreen
    val sourceY = cropTop(state) + focalY * oldPerScreen
    val zoom = (state.zoom * factor).coerceIn(minZoom, maxZoom)
    val newWidth = coverWidth / zoom
    val newHeight = coverHeight / zoom
    val newPerScreen = newWidth / openingWidth
    val left = sourceX - focalX * newPerScreen
    val top = sourceY - focalY * newPerScreen
    return clamp(CropState(zoom = zoom, centerX = left + newWidth / 2, centerY = top + newHeight / 2))
}

/** One step of a pinch-and-drag gesture: zoom around [centroidX], [centroidY], then pan by [panX], [panY]. */
internal fun CropGeometry.transform(
    state: CropState,
    centroidX: Double,
    centroidY: Double,
    panX: Double,
    panY: Double,
    factor: Double,
    openingWidth: Double,
): CropState = pan(zoomAround(state, factor, centroidX, centroidY, openingWidth), panX, panY, openingWidth)

/** The crop at [state] after one step of a gesture around [centroid], when the TV's [frame] lies there on the stage. */
internal fun CropGeometry.followed(
    state: CropState,
    frame: Rect,
    centroid: Offset,
    pan: Offset,
    zoom: Float,
): CropState {
    val opening = frame.partOf(this.opening)
    return transform(
        state = state,
        centroidX = (centroid.x - opening.left).toDouble(),
        centroidY = (centroid.y - opening.top).toDouble(),
        panX = pan.x.toDouble(),
        panY = pan.y.toDouble(),
        factor = zoom.toDouble(),
        openingWidth = opening.width.toDouble(),
    )
}
