package com.mena97villalobos.theframer.fit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import androidx.exifinterface.media.ExifInterface
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.gallery.galleryUserAgent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.copyTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.max

private const val DOWNLOAD_DIR = "fit-downloads"

internal actual suspend fun loadImage(source: ImageSource): LoadedImage = withContext(Dispatchers.IO) {
    deleteStaleDownloads()
    val location = when (source) {
        is ImageSource.Local -> source.uri
        is ImageSource.Remote -> download(source.url)
    }
    val uri = Uri.parse(location)
    val orientation = readOrientation(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    val rawWidth = bounds.outWidth
    val rawHeight = bounds.outHeight
    check(rawWidth > 0 && rawHeight > 0) { "This file is not a picture the phone can open." }
    val preview = decodePreview(uri, rawWidth, rawHeight, orientation)
    LoadedImage(
        preview = preview.asImageBitmap(),
        width = orientation.orientedWidth(rawWidth, rawHeight),
        height = orientation.orientedHeight(rawWidth, rawHeight),
        rawWidth = rawWidth,
        rawHeight = rawHeight,
        orientation = orientation,
        location = location,
    )
}

/** Deletes downloaded paintings older than [DOWNLOAD_MAX_AGE_MILLIS]. */
private fun deleteStaleDownloads() {
    val dir = File(AndroidAppContext.get().cacheDir, DOWNLOAD_DIR)
    filesOlderThan(dir.storedFiles(), System.currentTimeMillis(), DOWNLOAD_MAX_AGE_MILLIS)
        .forEach { File(dir, it.name).delete() }
}

/** Downloads [url] once into the cache and returns the file's `file://` URI. */
private suspend fun download(url: String): String {
    require(url.startsWith("https://")) { "Only https downloads are allowed." }
    val dir = File(AndroidAppContext.get().cacheDir, DOWNLOAD_DIR).apply { mkdirs() }
    val file = File(dir, "remote-${sha256(url)}")
    if (!file.isFile || file.length() == 0L) {
        val partial = File(dir, "${file.name}.part")
        try {
            HttpClient(OkHttp) { install(UserAgent) { agent = galleryUserAgent } }.use { client ->
                client.prepareGet(url).execute { response ->
                    check(response.status.isSuccess()) {
                        "The museum's server did not send the picture (HTTP ${response.status.value})."
                    }
                    partial.outputStream().use { response.bodyAsChannel().copyTo(it) }
                }
            }
            check(partial.renameTo(file)) { "The download could not be saved." }
        } catch (offline: IOException) {
            partial.delete()
            throw IOException("The picture could not be downloaded. Check the connection and try again.", offline)
        } catch (failure: Exception) {
            partial.delete()
            throw failure
        }
    }
    return Uri.fromFile(file).toString()
}

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }

/** The EXIF orientation of [uri]; [ExifOrientation.Normal] when it has none or it cannot be read. */
private fun readOrientation(uri: Uri): ExifOrientation = catchingFailure {
    openStream(uri).use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }
}.map(ExifOrientation::fromCode).getOrDefault(ExifOrientation.Normal)

/** Decodes a preview whose long side is about [PREVIEW_LONG_SIDE], already turned by [orientation]. */
private fun decodePreview(uri: Uri, rawWidth: Int, rawHeight: Int, orientation: ExifOrientation): Bitmap {
    val options = BitmapFactory.Options().apply {
        inSampleSize = largestSampleSizeKeeping(max(rawWidth, rawHeight), PREVIEW_LONG_SIDE)
    }
    val decoded: Bitmap? = openStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
    val sampled = checkNotNull(decoded) { "This file is not a picture the phone can open." }
    val longSide = max(sampled.width, sampled.height)
    val scale = if (longSide > PREVIEW_LONG_SIDE) PREVIEW_LONG_SIDE.toFloat() / longSide else 1f
    if (scale == 1f && orientation == ExifOrientation.Normal) return sampled
    val matrix = orientationMatrix(orientation, sampled.width, sampled.height).apply { postScale(scale, scale) }
    val turned = Bitmap.createBitmap(sampled, 0, 0, sampled.width, sampled.height, matrix, true)
    if (turned !== sampled) sampled.recycle()
    return turned
}
