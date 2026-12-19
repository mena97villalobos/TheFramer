package com.mena97villalobos.theframer.fit

/**
 * The eight EXIF orientations: how the stored (raw) pixels turn into the picture as it should be shown (oriented).
 * [code] is the EXIF tag value.
 */
internal enum class ExifOrientation(val code: Int, val swapsAxes: Boolean) {
    Normal(code = 1, swapsAxes = false),
    FlipHorizontal(code = 2, swapsAxes = false),
    Rotate180(code = 3, swapsAxes = false),
    FlipVertical(code = 4, swapsAxes = false),
    Transpose(code = 5, swapsAxes = true),
    Rotate90(code = 6, swapsAxes = true),
    Transverse(code = 7, swapsAxes = true),
    Rotate270(code = 8, swapsAxes = true),
    ;

    /** Oriented width of a raw [rawWidth] by [rawHeight] image. */
    fun orientedWidth(rawWidth: Int, rawHeight: Int): Int = if (swapsAxes) rawHeight else rawWidth

    /** Oriented height of a raw [rawWidth] by [rawHeight] image. */
    fun orientedHeight(rawWidth: Int, rawHeight: Int): Int = if (swapsAxes) rawWidth else rawHeight

    /**
     * Maps [rect], in oriented coordinates of a raw [rawWidth] by [rawHeight] image, to the raw pixels it came from.
     * Region decoders read raw pixels, so the export decodes this rectangle and then orients it.
     */
    fun orientedToRaw(rect: PixelRect, rawWidth: Int, rawHeight: Int): PixelRect = when (this) {
        Normal -> rect
        FlipHorizontal -> PixelRect(rawWidth - rect.right, rect.top, rect.width, rect.height)
        Rotate180 -> PixelRect(rawWidth - rect.right, rawHeight - rect.bottom, rect.width, rect.height)
        FlipVertical -> PixelRect(rect.left, rawHeight - rect.bottom, rect.width, rect.height)
        Transpose -> PixelRect(rect.top, rect.left, rect.height, rect.width)
        Rotate90 -> PixelRect(rect.top, rawHeight - rect.right, rect.height, rect.width)
        Transverse -> PixelRect(rawWidth - rect.bottom, rawHeight - rect.right, rect.height, rect.width)
        Rotate270 -> PixelRect(rawWidth - rect.bottom, rect.left, rect.height, rect.width)
    }

    /**
     * The affine transform that turns a raw [width] by [height] bitmap into its oriented form, as the six values
     * `[a, b, c, d, e, f]` of `x' = a*x + b*y + c` and `y' = d*x + e*y + f` (continuous pixel-edge coordinates).
     */
    fun rawToOrientedAffine(width: Double, height: Double): DoubleArray = when (this) {
        Normal -> doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        FlipHorizontal -> doubleArrayOf(-1.0, 0.0, width, 0.0, 1.0, 0.0)
        Rotate180 -> doubleArrayOf(-1.0, 0.0, width, 0.0, -1.0, height)
        FlipVertical -> doubleArrayOf(1.0, 0.0, 0.0, 0.0, -1.0, height)
        Transpose -> doubleArrayOf(0.0, 1.0, 0.0, 1.0, 0.0, 0.0)
        Rotate90 -> doubleArrayOf(0.0, -1.0, height, 1.0, 0.0, 0.0)
        Transverse -> doubleArrayOf(0.0, -1.0, height, -1.0, 0.0, width)
        Rotate270 -> doubleArrayOf(0.0, 1.0, 0.0, -1.0, 0.0, width)
    }

    internal companion object {
        /** The orientation for EXIF tag value [code]; anything unknown or missing is [Normal]. */
        fun fromCode(code: Int): ExifOrientation = entries.firstOrNull { it.code == code } ?: Normal
    }
}
