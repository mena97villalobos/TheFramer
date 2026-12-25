package com.mena97villalobos.theframer.fit

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

private const val JPEG_QUALITY = 92
private const val JPEG_MIME = "image/jpeg"
private const val PHOTOS_ALBUM = "TheFramer"
private const val NOT_PREPARED = "The picture could not be prepared. Try again."
private const val NOT_SAVED = "Photos did not accept the picture. Try again."

internal actual suspend fun exportCrop(image: LoadedImage, crop: PixelRect): ExportedImage =
    withContext(Dispatchers.IO) {
        explaining(NOT_PREPARED) {
            val plan = planExport(crop, image.orientation, image.rawWidth, image.rawHeight)
            // The download may be gone by now: Android empties the cache when it needs the room.
            val region = decodeRegion(locate(image.source), plan)
            val panel = try {
                currentCoroutineContext().ensureActive()
                region.onWhiteSheet(image.orientation, FramePanel.WIDTH, FramePanel.HEIGHT)
            } finally {
                region.recycle()
            }
            val file = try {
                writeExport(panel)
            } finally {
                panel.recycle()
            }
            val note = ExportNote(image.source.credit, image.source)
            writeNote(file, note)
            pruneExports()
            exportedImage(file, note)
        }
    }

/** Writes [panel] to the exports folder. The file gets its name when it is complete; cancelled, it leaves nothing. */
private suspend fun writeExport(panel: Bitmap): File {
    val file = File(exportsDir(), "frame-${System.currentTimeMillis()}.jpg")
    val part = File(file.path + PART_SUFFIX)
    try {
        val written = storing {
            part.outputStream().use { panel.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        }
        currentCoroutineContext().ensureActive()
        if (!written || !part.renameTo(file)) throw PictureProblem(NO_ROOM)
    } finally {
        part.delete()
    }
    return file
}

internal actual suspend fun loadExportPreview(image: ExportedImage): ImageBitmap = withContext(Dispatchers.IO) {
    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
    val bitmap: Bitmap? = BitmapFactory.decodeFile(image.path, options)
    checkNotNull(bitmap) { "The exported picture could not be read back." }.asImageBitmap()
}

internal actual suspend fun saveToPhotos(image: ExportedImage) = withContext(Dispatchers.IO) {
    explaining(NOT_SAVED) {
        val source = File(image.path)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, source.name)
            put(MediaStore.Images.Media.MIME_TYPE, JPEG_MIME)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$PHOTOS_ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val item: Uri = resolver.insert(collection, values) ?: throw PictureProblem(NOT_SAVED)
        try {
            val output = resolver.openOutputStream(item) ?: throw PictureProblem(NOT_SAVED)
            output.use { out -> source.inputStream().use { it.copyTo(out) } }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(item, done, null, null)
        } catch (failure: Exception) {
            resolver.delete(item, null, null)
            throw failure
        }
        Unit
    }
}

internal actual fun cropPreview(image: LoadedImage, crop: PixelRect): Any {
    val preview = image.preview.asAndroidBitmap()
    val rect = crop.scaledTo(preview.width, preview.height, image.width, image.height)
    return Bitmap.createBitmap(preview, rect.left, rect.top, rect.width, rect.height)
}

/**
 * Decodes [ExportPlan.rawRect] at [ExportPlan.sampleSize], falling back to a whole-image decode for formats the region
 * decoder cannot read.
 */
private fun decodeRegion(uri: Uri, plan: ExportPlan): Bitmap {
    val rect = plan.rawRect.let { Rect(it.left, it.top, it.right, it.bottom) }
    val options = BitmapFactory.Options().apply {
        inSampleSize = plan.sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val viaRegion = catchingFailure {
        openStream(uri).use { stream ->
            val decoder: BitmapRegionDecoder? = BitmapRegionDecoder.newInstance(stream)
            val opened = checkNotNull(decoder) { "No region decoder for this picture." }
            try {
                opened.decodeRegion(rect, options)
            } finally {
                opened.recycle()
            }
        }
    }.getOrNull()
    return viaRegion ?: decodeRegionFromWhole(uri, rect, options)
}

private fun decodeRegionFromWhole(uri: Uri, rect: Rect, options: BitmapFactory.Options): Bitmap {
    val decoded: Bitmap? = openStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
    val whole = decoded ?: throw PictureProblem(NOT_A_PICTURE)
    val sample = options.inSampleSize.coerceAtLeast(1)
    val left = (rect.left / sample).coerceIn(0, whole.width - 1)
    val top = (rect.top / sample).coerceIn(0, whole.height - 1)
    val width = (rect.width() / sample).coerceIn(1, whole.width - left)
    val height = (rect.height() / sample).coerceIn(1, whole.height - top)
    val region = Bitmap.createBitmap(whole, left, top, width, height)
    if (region !== whole) whole.recycle()
    return region
}
