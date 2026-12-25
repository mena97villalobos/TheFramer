package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.ImageBitmap
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import kotlin.coroutines.cancellation.CancellationException

/**
 * A picture opened for the editor: a [preview] to draw, smaller and already turned upright, and what the export needs
 * to read the original [source] again. The crop math works in the original's pixels, [width] by [height] once turned.
 */
internal class LoadedImage(
    val preview: ImageBitmap,
    val source: ImageSource,
    val rawWidth: Int,
    val rawHeight: Int,
    val orientation: ExifOrientation,
) {
    val width: Int = orientation.orientedWidth(rawWidth, rawHeight)
    val height: Int = orientation.orientedHeight(rawWidth, rawHeight)

    /** Where the crop may go and where it starts, for the editor, for Reset and for a picture sent as it is. */
    val geometry: CropGeometry = CropGeometry(
        imageWidth = width,
        imageHeight = height,
        content = contentInsideBorders(preview.grid()).scaledTo(width, height, preview.width, preview.height),
    )
}

private fun ImageBitmap.grid() = PixelGrid(width, height) { part ->
    IntArray(part.width * part.height).also { readPixels(it, part.left, part.top, part.width, part.height) }
}

/** The credit a museum picture carries; the user's own photo has none. */
internal val ImageSource.credit: ArtworkCredit? get() = (this as? ImageSource.Remote)?.credit

/**
 * Opens [source]: downloads a museum picture first, telling [onProgress] the share that arrived when it is known, reads
 * the EXIF orientation and decodes a preview. Throws a [PictureProblem].
 */
internal expect suspend fun loadImage(source: ImageSource, onProgress: (Float) -> Unit = {}): LoadedImage

/** Writes [crop] (oriented source pixels) of [image] as a JPEG at the panel size. Throws a [PictureProblem]. */
internal expect suspend fun exportCrop(image: LoadedImage, crop: PixelRect): ExportedImage

/** [crop] of [image] as the editor shows it, for the app's image loader. */
internal expect fun cropPreview(image: LoadedImage, crop: PixelRect): Any

/** A screen-sized preview of an exported JPEG. */
internal expect suspend fun loadExportPreview(image: ExportedImage): ImageBitmap

/** Copies [image] into the shared photo library. Throws a [PictureProblem]. */
internal expect suspend fun saveToPhotos(image: ExportedImage)

/** Which raw pixels to decode for a crop, and the decoder sample size that keeps it at least panel-wide. */
internal data class ExportPlan(val rawRect: PixelRect, val sampleSize: Int)

/** The [ExportPlan] for [crop], given in oriented pixels of a raw [rawWidth] by [rawHeight] image. */
internal fun planExport(crop: PixelRect, orientation: ExifOrientation, rawWidth: Int, rawHeight: Int): ExportPlan =
    ExportPlan(
        rawRect = orientation.orientedToRaw(crop, rawWidth, rawHeight),
        sampleSize = largestSampleSizeKeeping(crop.width, FramePanel.WIDTH),
    )

/**
 * The affine transform (as in [ExifOrientation.rawToOrientedAffine]) that orients a decoded raw region of
 * [regionWidth] by [regionHeight] pixels and stretches it onto a whole sheet of [width] by [height].
 */
internal fun sheetAffine(
    orientation: ExifOrientation,
    regionWidth: Int,
    regionHeight: Int,
    width: Int,
    height: Int,
): Affine = orientation.rawToOrientedAffine(regionWidth.toDouble(), regionHeight.toDouble()).thenScale(
    sx = width.toDouble() / orientation.orientedWidth(regionWidth, regionHeight),
    sy = height.toDouble() / orientation.orientedHeight(regionWidth, regionHeight),
)

/** Runs [block], turning any failure but cancellation into a failed [Result]. */
internal inline fun <T> catchingFailure(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}

/** Runs [block]; a failure without a sentence for the user leaves as a [PictureProblem] that says [otherwise]. */
internal inline fun <T> explaining(otherwise: String, block: () -> T): T = catchingFailure(block).getOrElse { failure ->
    throw failure as? PictureProblem ?: PictureProblem(otherwise, failure)
}
