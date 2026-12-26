package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.FramePanel
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Width, in pixels, of the widest crop in the picture the editor draws: sharp on the phone, with some room to zoom. */
internal const val PREVIEW_CROP_WIDTH = 2048

/** The most pixels that picture may have; what lies beside the crop of a long panorama would fill the memory. */
internal const val PREVIEW_MAX_PIXELS = 12_000_000

/** How much smaller, at most 1, the editor draws a picture of [width] by [height] pixels. */
internal fun previewScale(width: Int, height: Int): Double {
    val sharp = PREVIEW_CROP_WIDTH / CropGeometry(width, height).coverWidth
    val fitting = sqrt(PREVIEW_MAX_PIXELS / (width.toDouble() * height))
    return minOf(1.0, sharp, fitting)
}

/**
 * The largest power-of-two decoder sample size that still leaves [size] pixels at [target] or more after sampling;
 * 1 when [size] is already at or under [target].
 */
internal fun largestSampleSizeKeeping(size: Int, target: Int): Int {
    require(target > 0) { "Target must be positive: $target" }
    var sample = 1
    while (size / (sample * 2) >= target) sample *= 2
    return sample
}

/** The files a decoder makes smaller evenly. Of any other it drops the rows and the columns in between. */
private val EvenlySampled = setOf("image/jpeg", "image/webp")

/** The most pixels decoded to be made smaller afterwards: four panels, as many as a crop without a margin can have. */
private const val MOST_TO_HALVE = 4L * FramePanel.WIDTH * FramePanel.HEIGHT

/**
 * The decoder sample size for [pixels] pixels of a file of [type] when [wanted], a power of two, would do. Dropped rows
 * and columns turn the weave of a canvas and the lines of a print into false stripes, so a file that is not
 * [EvenlySampled] is decoded larger, as far as the memory goes: what is left of [wanted] is up to the caller, evenly.
 */
internal fun sampleSizeFor(type: String?, wanted: Int, pixels: Long): Int {
    if (type in EvenlySampled) return wanted
    return generateSequence(1) { it * 2 }.first { it >= wanted || pixels / (it * it) <= MOST_TO_HALVE }
}

/** A human size for [bytes]: bytes, KB or MB with one decimal (1 KB = 1024 bytes). */
internal fun formatFileSize(bytes: Long): String = when {
    bytes < KIBI -> "$bytes B"
    bytes < KIBI * KIBI -> "${oneDecimal(bytes / KIBI.toDouble())} KB"
    else -> "${oneDecimal(bytes / (KIBI * KIBI).toDouble())} MB"
}

/** [value] with one decimal, for people. */
internal fun oneDecimal(value: Double): String {
    val tenths = (value * TEN).roundToLong()
    return "${tenths / TEN}.${tenths % TEN}"
}

private const val KIBI = 1024L
private const val TEN = 10
