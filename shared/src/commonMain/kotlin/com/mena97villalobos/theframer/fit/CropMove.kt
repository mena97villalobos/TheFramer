package com.mena97villalobos.theframer.fit

import kotlin.math.max
import kotlin.math.min

/** How far one step goes, as a share of the crop. */
private const val STEP = 0.1

/** How much more of the picture there must be one way, as a share of the crop, to offer steps that way. */
private const val WORTH_A_STEP = 0.02

/** One step of the crop over the picture, without a drag: [across] times its width and [down] times its height. */
internal enum class CropMove(val label: String, val across: Double, val down: Double) {
    Left("Move left", across = -STEP, down = 0.0),
    Up("Move up", across = 0.0, down = -STEP),
    Down("Move down", across = 0.0, down = STEP),
    Right("Move right", across = STEP, down = 0.0),
}

/**
 * The crop at [state] one [step] further, up to the edge of the picture. A border that was left out stays out: only a
 * drag or zooming out brings it back.
 */
internal fun CropGeometry.move(state: CropState, step: CropMove): CropState = clamp(
    state.copy(
        centerX = stepped(state.centerX, step.across * cropWidth(state), content.left, content.right, cropWidth(state)),
        centerY = stepped(state.centerY, step.down * cropHeight(state), content.top, content.bottom, cropHeight(state)),
    ),
)

/** The [center] of a crop of [size], moved [by] so much, but not past [low] or [high] and never the other way. */
private fun stepped(center: Double, by: Double, low: Int, high: Int, size: Double): Double = when {
    by < 0 -> min(center, max(low + size / 2, center + by))
    by > 0 -> max(center, min(high - size / 2, center + by))
    else -> center
}

/**
 * The ways there is more of the picture than the crop at [state] shows: up and down in most pictures, left and right in
 * a wide one, and all four once it is zoomed.
 */
internal fun CropGeometry.movesAt(state: CropState): List<CropMove> {
    val isWider = content.width > cropWidth(state) * (1 + WORTH_A_STEP)
    val isTaller = content.height > cropHeight(state) * (1 + WORTH_A_STEP)
    return CropMove.entries.filter { if (it.across == 0.0) isTaller else isWider }
}
