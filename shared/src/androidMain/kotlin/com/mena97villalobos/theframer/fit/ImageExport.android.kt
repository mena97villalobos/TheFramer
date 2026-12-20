package com.mena97villalobos.theframer.fit

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val JPEG_QUALITY = 92
private const val JPEG_MIME = "image/jpeg"
internal const val EXPORT_DIR = "exports"
private const val PHOTOS_ALBUM = "TheFramer"
private const val EXPORT_PREVIEW_SAMPLE = 2

internal actual suspend fun exportCrop(image: LoadedImage, crop: PixelRect, credit: ArtworkCredit?): ExportedImage =
    withContext(Dispatchers.IO) {
        val plan = planExport(crop, image.orientation, image.rawWidth, image.rawHeight)
        val region = decodeRegion(Uri.parse(image.location), plan)
        val output = try {
            renderToPanel(region, image.orientation)
        } finally {
            region.recycle()
        }
        val dir = File(AndroidAppContext.get().filesDir, EXPORT_DIR).apply { mkdirs() }
        val file = File(dir, "frame-${System.currentTimeMillis()}.jpg")
        try {
            val written = file.outputStream().use { output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            check(written) { "The JPEG could not be written." }
        } catch (failure: Exception) {
            file.delete()
            throw failure
        } finally {
            output.recycle()
        }
        filesBeyondNewest(dir.storedFiles(), EXPORTS_KEPT).forEach { File(dir, it.name).delete() }
        ExportedImage(
            path = file.absolutePath,
            width = FramePanel.WIDTH,
            height = FramePanel.HEIGHT,
            sizeBytes = file.length(),
            credit = credit,
        )
    }

internal actual suspend fun loadExportPreview(image: ExportedImage): ImageBitmap = withContext(Dispatchers.IO) {
    val options = BitmapFactory.Options().apply { inSampleSize = EXPORT_PREVIEW_SAMPLE }
    val bitmap: Bitmap? = BitmapFactory.decodeFile(image.path, options)
    checkNotNull(bitmap) { "The exported picture could not be read back." }.asImageBitmap()
}

internal actual suspend fun saveToPhotos(image: ExportedImage) = withContext(Dispatchers.IO) {
    val source = File(image.path)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, source.name)
        put(MediaStore.Images.Media.MIME_TYPE, JPEG_MIME)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$PHOTOS_ALBUM")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val item: Uri? = resolver.insert(collection, values)
    checkNotNull(item) { "Photos did not accept the picture." }
    try {
        val output = checkNotNull(resolver.openOutputStream(item)) { "Photos did not accept the picture." }
        output.use { out -> source.inputStream().use { it.copyTo(out) } }
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        resolver.update(item, done, null, null)
    } catch (failure: Exception) {
        resolver.delete(item, null, null)
        throw failure
    }
    Unit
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
    val whole = checkNotNull(decoded) { "The picture could not be decoded." }
    val sample = options.inSampleSize.coerceAtLeast(1)
    val left = (rect.left / sample).coerceIn(0, whole.width - 1)
    val top = (rect.top / sample).coerceIn(0, whole.height - 1)
    val width = (rect.width() / sample).coerceIn(1, whole.width - left)
    val height = (rect.height() / sample).coerceIn(1, whole.height - top)
    val region = Bitmap.createBitmap(whole, left, top, width, height)
    if (region !== whole) whole.recycle()
    return region
}

/** Orients [region] and scales it with filtering onto a new panel-sized bitmap. */
private fun renderToPanel(region: Bitmap, orientation: ExifOrientation): Bitmap {
    val output = Bitmap.createBitmap(FramePanel.WIDTH, FramePanel.HEIGHT, Bitmap.Config.ARGB_8888)
    val matrix = Matrix().apply { setAffine(exportAffine(orientation, region.width, region.height)) }
    Canvas(output).drawBitmap(region, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
    return output
}
