package com.mena97villalobos.theframer.fit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint

private const val MATRIX_SIZE = 9

/** No copy of a picture is made with fewer pixels across or down than this: nothing is drawn that small. */
private const val SMALLEST_COPY = 128

/**
 * This bitmap, turned by [orientation] and stretched, on a new sheet of [width] by [height] pixels. The sheet is white:
 * a JPEG has no transparency, and would show the transparent parts of a picture in black.
 */
internal fun Bitmap.onWhiteSheet(orientation: ExifOrientation, width: Int, height: Int): Bitmap {
    val affine = sheetAffine(orientation, this.width, this.height, width, height)
    val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    sheet.eraseColor(Color.WHITE)
    Canvas(sheet).drawBitmap(this, affine.toMatrix(), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
    return sheet
}

/** Copies of this bitmap, each half as wide and as high as the one before, down to the size of a small picture. */
internal fun Bitmap.halves(): List<Bitmap> = generateSequence(this) { it.half() }
    .drop(1)
    .takeWhile { minOf(it.width, it.height) >= SMALLEST_COPY }
    .toList()

/** This bitmap made smaller by [factor], a power of two, evenly. The larger ones are let go. */
internal fun Bitmap.madeSmaller(factor: Int): Bitmap {
    if (factor <= 1) return this
    val half = half()
    if (half !== this) recycle()
    return half.madeSmaller(factor / 2)
}

/**
 * Every two by two pixels as one. A last odd column or row is left out: shared out over the others, it would make some
 * of them count for less, and those in the middle for nothing.
 */
private fun Bitmap.half(): Bitmap {
    val across = if (width > 1) 2 else 1
    val down = if (height > 1) 2 else 1
    val toHalf = Matrix().apply { setScale(1f / across, 1f / down) }
    return Bitmap.createBitmap(this, 0, 0, width - width % across, height - height % down, toHalf, true)
}

private fun Affine.toMatrix(): Matrix {
    val values = FloatArray(MATRIX_SIZE)
    listOf(a, b, c, d, e, f).forEachIndexed { index, value -> values[index] = value.toFloat() }
    values[MATRIX_SIZE - 1] = 1f
    return Matrix().apply { setValues(values) }
}
