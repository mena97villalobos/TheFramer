package com.mena97villalobos.theframer.fit

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.Size
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

private const val MATRIX_SIZE = 9
private const val PHOTO_GONE = "The photo is no longer on this phone."
private const val PHOTO_CLOSED = "TheFramer may no longer open this photo. Choose it again."

/** What a file is called until it is complete; a file with this ending is never read. */
internal const val PART_SUFFIX = ".part"

internal const val NOT_A_PICTURE = "This file is not a picture the phone can open."
internal const val NO_ROOM = "The phone has no room for the picture."
internal const val TOO_LARGE = "This picture is too large for the phone to open."

/** The app's content resolver. */
internal val resolver: ContentResolver get() = AndroidAppContext.get().contentResolver

/**
 * Runs [block], which decodes or draws a picture, away from the screen. Whatever goes wrong leaves as a
 * [PictureProblem], also when the memory is too small for the picture: that would end the app otherwise.
 */
internal suspend fun <T> pictureWork(otherwise: String, block: suspend () -> T): T = withContext(Dispatchers.IO) {
    try {
        explaining(otherwise) { block() }
    } catch (full: OutOfMemoryError) {
        throw PictureProblem(TOO_LARGE, full)
    }
}

/** Runs [write]. In the app's own folders, the one thing that makes writing fail is a full phone. */
internal inline fun <T> storing(write: () -> T): T = try {
    write()
} catch (full: IOException) {
    throw PictureProblem(NO_ROOM, full)
}

/** A fresh stream over [uri] (a `content://` or `file://` URI). */
internal fun openStream(uri: Uri): InputStream {
    val stream: InputStream? = try {
        resolver.openInputStream(uri)
    } catch (_: FileNotFoundException) {
        null
    } catch (closed: SecurityException) {
        throw PictureProblem(PHOTO_CLOSED, closed)
    }
    return stream ?: throw PictureProblem(PHOTO_GONE)
}

/** The size the picture at [uri] is stored at, before its EXIF turn; null when the phone cannot open it. */
internal fun storedSize(uri: Uri): Size? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    return if (bounds.outWidth > 0 && bounds.outHeight > 0) Size(bounds.outWidth, bounds.outHeight) else null
}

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

private fun Affine.toMatrix(): Matrix {
    val values = FloatArray(MATRIX_SIZE)
    listOf(a, b, c, d, e, f).forEachIndexed { index, value -> values[index] = value.toFloat() }
    values[MATRIX_SIZE - 1] = 1f
    return Matrix().apply { setValues(values) }
}

/** The plain files in this folder with their modified times; empty when the folder does not exist. */
internal fun File.storedFiles(): List<StoredFile> =
    listFiles()?.filter { it.isFile }?.map { StoredFile(it.name, it.lastModified()) }.orEmpty()
