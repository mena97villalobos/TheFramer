package com.mena97villalobos.theframer.fit

import kotlin.math.roundToLong

/** Long side, in pixels, of the picture the editor draws while you crop. */
internal const val PREVIEW_LONG_SIDE = 2048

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

/** A human size for [bytes]: bytes, KB or MB with one decimal (1 KB = 1024 bytes). */
internal fun formatFileSize(bytes: Long): String = when {
    bytes < KIBI -> "$bytes B"
    bytes < KIBI * KIBI -> "${oneDecimal(bytes / KIBI.toDouble())} KB"
    else -> "${oneDecimal(bytes / (KIBI * KIBI).toDouble())} MB"
}

private fun oneDecimal(value: Double): String {
    val tenths = (value * TEN).roundToLong()
    return "${tenths / TEN}.${tenths % TEN}"
}

private const val KIBI = 1024L
private const val TEN = 10
