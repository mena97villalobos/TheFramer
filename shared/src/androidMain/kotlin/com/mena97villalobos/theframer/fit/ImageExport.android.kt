package com.mena97villalobos.theframer.fit

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

private const val JPEG_QUALITY = 92
private const val JPEG_MIME = "image/jpeg"
private const val PHOTOS_ALBUM = "TheFramer"

/** How many times smaller than the panel the picture in the send sheet is painted: about the widest it shows there. */
private const val SMALLER = 4

/** The most pixels decoded at once, four bytes each: Android ends an app that takes much more memory. */
private const val MAX_DECODED_PIXELS = 64_000_000L
private const val NOT_PREPARED = "The picture could not be prepared. Try again."
private const val NOT_SAVED = "Photos did not accept the picture. Try again."
private const val CHANGED = "This picture was changed after you opened it. Open it again."

internal actual suspend fun exportCrop(crop: PictureCrop): ExportedImage =
    pictureWork(NOT_PREPARED) {
        val source = crop.original.source
        // The download may be gone by now: Android empties the cache when it needs the room.
        val uri = locate(source)
        checkUnchanged(uri, crop.original)
        val region = decodeRegion(uri, crop)
        val panel = try {
            currentCoroutineContext().ensureActive()
            region.onSheet(
                orientation = crop.original.orientation,
                width = FramePanel.WIDTH,
                height = FramePanel.HEIGHT,
                place = crop.place,
                layers = crop.margin?.layers.orEmpty(),
            )
        } finally {
            region.recycle()
        }
        val file = try {
            writeExport(panel)
        } finally {
            panel.recycle()
        }
        val note = ExportNote(crop)
        writeNote(file, note)
        pruneExports()
        exportedImage(file, note)
    }

/** Fails when [original] is not at [uri] any more. A photo that was cropped or turned meanwhile keeps its address. */
private fun checkUnchanged(uri: Uri, original: OriginalImage) {
    val stored = storedSize(uri) ?: throw PictureProblem(NOT_A_PICTURE)
    if (stored != Size(original.rawWidth, original.rawHeight)) throw PictureProblem(CHANGED)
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

internal actual suspend fun saveToPhotos(image: ExportedImage) = pictureWork(NOT_SAVED) {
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

internal actual fun LoadedImage.cropPreview(crop: PictureCrop): Any {
    val margin = crop.margin ?: return partOf(preview, crop.rect)
    val place = margin.place.small()
    // How wide all of the picture would be there.
    val copy = copyFor(original.width * place.width / crop.rect.width)
    return partOf(copy, crop.rect).onSheet(
        orientation = ExifOrientation.Normal,
        width = WholePanel.small().width,
        height = WholePanel.small().height,
        place = place,
        layers = margin.layers.map { it.copy(part = it.part.small()) },
    )
}

/** [rect], given in the pixels of the original, out of a smaller [copy] of the picture. */
private fun LoadedImage.partOf(copy: ImageBitmap, rect: PixelRect): Bitmap {
    val part = rect.scaledTo(copy.width, copy.height, original.width, original.height)
    return Bitmap.createBitmap(copy.asAndroidBitmap(), part.left, part.top, part.width, part.height)
}

/** This part of the panel on a sheet the size of the send sheet's picture. */
private fun PixelRect.small(): PixelRect =
    scaledTo(WholePanel.width / SMALLER, WholePanel.height / SMALLER, WholePanel.width, WholePanel.height)

/**
 * Decodes the part of the picture at [uri] that [crop] needs, at least as large as it goes on the panel, falling back
 * to decoding all of the picture for formats the region decoder cannot read.
 */
private fun decodeRegion(uri: Uri, crop: PictureCrop): Bitmap {
    val original = crop.original
    val plan = planExport(
        crop = crop.rect,
        orientation = original.orientation,
        rawWidth = original.rawWidth,
        rawHeight = original.rawHeight,
        panelWidth = crop.place.width,
    )
    val rect = plan.rawRect.toRect()
    val type = storedType(uri)
    val sample = sampleSizeFor(type, plan.sampleSize, pixels = rect.width().toLong() * rect.height())
    val viaRegion = catchingFailure { decodeRegionAlone(uri, rect, sample) }.getOrNull()
    if (viaRegion != null) return viaRegion.madeSmaller(plan.sampleSize / sample)
    val pixels = original.rawWidth.toLong() * original.rawHeight
    val sampleOfWhole = sampleSizeFor(type, plan.sampleSize, pixels)
    if (pixels / (sampleOfWhole * sampleOfWhole) > MAX_DECODED_PIXELS) throw PictureProblem(TOO_LARGE)
    return decodeRegionFromWhole(uri, rect, sampleOfWhole).madeSmaller(plan.sampleSize / sampleOfWhole)
}

private fun sampledBy(sample: Int) = BitmapFactory.Options().apply {
    inSampleSize = sample
    inPreferredConfig = Bitmap.Config.ARGB_8888
}

private fun decodeRegionAlone(uri: Uri, rect: Rect, sample: Int): Bitmap? = openStream(uri).use { stream ->
    val decoder: BitmapRegionDecoder? = BitmapRegionDecoder.newInstance(stream)
    val opened = checkNotNull(decoder) { "No region decoder for this picture." }
    try {
        opened.decodeRegion(rect, sampledBy(sample))
    } finally {
        opened.recycle()
    }
}

private fun decodeRegionFromWhole(uri: Uri, rect: Rect, sample: Int): Bitmap {
    val decoded: Bitmap? = openStream(uri).use { BitmapFactory.decodeStream(it, null, sampledBy(sample)) }
    val whole = decoded ?: throw PictureProblem(NOT_A_PICTURE)
    val left = (rect.left / sample).coerceIn(0, whole.width - 1)
    val top = (rect.top / sample).coerceIn(0, whole.height - 1)
    val width = (rect.width() / sample).coerceIn(1, whole.width - left)
    val height = (rect.height() / sample).coerceIn(1, whole.height - top)
    val region = Bitmap.createBitmap(whole, left, top, width, height)
    if (region !== whole) whole.recycle()
    return region
}
