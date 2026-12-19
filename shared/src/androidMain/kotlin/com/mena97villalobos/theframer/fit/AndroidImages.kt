package com.mena97villalobos.theframer.fit

import android.content.ContentResolver
import android.graphics.Matrix
import android.net.Uri
import com.mena97villalobos.theframer.core.AndroidAppContext
import java.io.File
import java.io.InputStream

private const val MATRIX_SIZE = 9

/** The app's content resolver. */
internal val resolver: ContentResolver get() = AndroidAppContext.get().contentResolver

/** A fresh stream over [uri] (a `content://` or `file://` URI). */
internal fun openStream(uri: Uri): InputStream {
    val stream: InputStream? = resolver.openInputStream(uri)
    return checkNotNull(stream) { "The picture could not be opened." }
}

/** A matrix that turns a raw [width] by [height] bitmap by [orientation]. */
internal fun orientationMatrix(orientation: ExifOrientation, width: Int, height: Int): Matrix =
    Matrix().apply { setAffine(orientation.rawToOrientedAffine(width.toDouble(), height.toDouble())) }

/** Sets this matrix to [affine]. */
internal fun Matrix.setAffine(affine: Affine) {
    val values = FloatArray(MATRIX_SIZE)
    listOf(affine.a, affine.b, affine.c, affine.d, affine.e, affine.f).forEachIndexed { index, value ->
        values[index] = value.toFloat()
    }
    values[MATRIX_SIZE - 1] = 1f
    setValues(values)
}

/** The plain files in this folder with their modified times; empty when the folder does not exist. */
internal fun File.storedFiles(): List<StoredFile> =
    listFiles()?.filter { it.isFile }?.map { StoredFile(it.name, it.lastModified()) }.orEmpty()
