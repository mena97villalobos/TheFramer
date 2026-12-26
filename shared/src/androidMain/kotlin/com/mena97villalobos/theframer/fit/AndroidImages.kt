package com.mena97villalobos.theframer.fit

import android.content.ContentResolver
import android.graphics.BitmapFactory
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
    val bounds = readBounds(uri)
    return if (bounds.outWidth > 0 && bounds.outHeight > 0) Size(bounds.outWidth, bounds.outHeight) else null
}

/** What kind of file the picture at [uri] is, "image/png" for one; null when the phone cannot tell. */
internal fun storedType(uri: Uri): String? = readBounds(uri).outMimeType

private fun readBounds(uri: Uri): BitmapFactory.Options {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    return bounds
}

/** The plain files in this folder with their modified times; empty when the folder does not exist. */
internal fun File.storedFiles(): List<StoredFile> =
    listFiles()?.filter { it.isFile }?.map { StoredFile(it.name, it.lastModified()) }.orEmpty()
