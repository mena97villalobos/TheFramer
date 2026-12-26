package com.mena97villalobos.theframer.fit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.exifinterface.media.ExifInterface
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.gallery.galleryImageHttp
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val DOWNLOAD_DIR = "fit-downloads"
private const val SECURE_SCHEME = "https://"
private const val NOT_TURNED = "The picture could not be turned. Try again."

private val downloads by lazy {
    PictureDownloads(
        dir = File(AndroidAppContext.get().cacheDir, DOWNLOAD_DIR),
        http = galleryImageHttp,
        opens = { it.isFile && storedSize(Uri.fromFile(it)) != null },
    )
}

internal actual suspend fun loadImage(source: ImageSource, onProgress: (Float) -> Unit): LoadedImage =
    pictureWork(NOT_A_PICTURE) {
        downloads.deleteOlderThan(DOWNLOAD_MAX_AGE_MILLIS)
        val uri = locate(source, onProgress)
        val stored = storedSize(uri) ?: throw PictureProblem(NOT_A_PICTURE)
        val orientation = readOrientation(uri)
        val preview = decodePreview(uri, stored, orientation)
        if (preview == null) {
            // Its header was fine, so only now the file turns out to be broken. The next try downloads it again.
            if (source is ImageSource.Remote) downloads.discard(source.url)
            throw PictureProblem(NOT_A_PICTURE)
        }
        val original = OriginalImage(source, stored.width, stored.height, orientation, bytes = fileSize(uri))
        loadedImage(preview, original)
    }

internal actual suspend fun LoadedImage.turnedRight(): LoadedImage = pictureWork(NOT_TURNED) {
    val upright = preview.asAndroidBitmap()
    val turned = upright.onWhiteSheet(ExifOrientation.Rotate90, width = upright.height, height = upright.width)
    loadedImage(turned, original.copy(orientation = original.orientation.turnedRight()))
}

private fun loadedImage(preview: Bitmap, original: OriginalImage): LoadedImage =
    LoadedImage(preview.asImageBitmap(), original, smaller = preview.halves().map { it.asImageBitmap() })

/** Where the pixels of [source] are: the photo itself, or the museum picture's file, downloaded when it is not here. */
internal suspend fun locate(source: ImageSource, onProgress: (Float) -> Unit = {}): Uri = when (source) {
    is ImageSource.Local -> Uri.parse(source.uri)

    is ImageSource.Remote -> {
        require(source.url.startsWith(SECURE_SCHEME)) { "Only https downloads are allowed." }
        Uri.fromFile(downloads.fetch(source.url, onProgress))
    }
}

/** The size of the file at [uri]; -1 when the phone does not say. */
private fun fileSize(uri: Uri): Long =
    catchingFailure { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull() ?: -1

/** The EXIF orientation of [uri]; [ExifOrientation.Normal] when it has none or it cannot be read. */
private fun readOrientation(uri: Uri): ExifOrientation = catchingFailure {
    openStream(uri).use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }
}.map(ExifOrientation::fromCode).getOrDefault(ExifOrientation.Normal)

/** Decodes what the editor draws, turned by [orientation]; null when the pixels cannot be read. */
private fun decodePreview(uri: Uri, stored: Size, orientation: ExifOrientation): Bitmap? {
    val width = orientation.orientedWidth(stored.width, stored.height)
    val height = orientation.orientedHeight(stored.width, stored.height)
    val scale = previewScale(width, height)
    val longSide = max(width, height)
    val options = BitmapFactory.Options().apply {
        inSampleSize = largestSampleSizeKeeping(longSide, (longSide * scale).roundToInt())
    }
    val sampled: Bitmap = openStream(uri).use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    return try {
        sampled.onWhiteSheet(
            orientation = orientation,
            width = (width * scale).roundToInt().coerceAtLeast(1),
            height = (height * scale).roundToInt().coerceAtLeast(1),
        )
    } finally {
        sampled.recycle()
    }
}
