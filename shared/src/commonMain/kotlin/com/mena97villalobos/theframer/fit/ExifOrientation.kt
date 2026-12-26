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
     * The affine transform that turns a raw [width] by [height] bitmap into its oriented form (continuous pixel-edge
     * coordinates).
     */
    fun rawToOrientedAffine(width: Double, height: Double): Affine = when (this) {
        Normal -> Affine(1.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        FlipHorizontal -> Affine(-1.0, 0.0, width, 0.0, 1.0, 0.0)
        Rotate180 -> Affine(-1.0, 0.0, width, 0.0, -1.0, height)
        FlipVertical -> Affine(1.0, 0.0, 0.0, 0.0, -1.0, height)
        Transpose -> Affine(0.0, 1.0, 0.0, 1.0, 0.0, 0.0)
        Rotate90 -> Affine(0.0, -1.0, height, 1.0, 0.0, 0.0)
        Transverse -> Affine(0.0, -1.0, height, -1.0, 0.0, width)
        Rotate270 -> Affine(0.0, 1.0, 0.0, -1.0, 0.0, width)
    }

    /** This orientation with the picture turned another quarter to the right. */
    fun turnedRight(): ExifOrientation = when (this) {
        Normal -> Rotate90
        Rotate90 -> Rotate180
        Rotate180 -> Rotate270
        Rotate270 -> Normal
        FlipHorizontal -> Transverse
        Transverse -> FlipVertical
        FlipVertical -> Transpose
        Transpose -> FlipHorizontal
    }

    internal companion object {
        /** The orientation for EXIF tag value [code]; anything unknown or missing is [Normal]. */
        fun fromCode(code: Int): ExifOrientation = entries.firstOrNull { it.code == code } ?: Normal
    }
}

/** The 2D affine transform `x' = a*x + b*y + c`, `y' = d*x + e*y + f`. */
internal data class Affine(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double,
    val e: Double,
    val f: Double,
) {
    /** This transform followed by a scale of [sx] horizontally and [sy] vertically. */
    fun thenScale(sx: Double, sy: Double): Affine = Affine(a * sx, b * sx, c * sx, d * sy, e * sy, f * sy)

    /** This transform followed by a move of [dx] to the right and [dy] down. */
    fun thenMove(dx: Double, dy: Double): Affine = copy(c = c + dx, f = f + dy)

    /** Where the point ([x], [y]) goes. */
    fun map(x: Double, y: Double): Pair<Double, Double> = (a * x + b * y + c) to (d * x + e * y + f)
}
