package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.ImageBitmap
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.ImageSource
import kotlin.coroutines.cancellation.CancellationException

/**
 * A picture opened for the editor: a downsampled, already oriented [preview] to draw, the full-resolution oriented
 * size ([width] by [height]) the crop math works in, and what the export needs to read the original again.
 */
internal class LoadedImage(
    val preview: ImageBitmap,
    val width: Int,
    val height: Int,
    val rawWidth: Int,
    val rawHeight: Int,
    val orientation: ExifOrientation,
    val location: String,
)

/** Opens [source]: downloads a remote picture to the cache first, reads its EXIF orientation and decodes a preview. */
internal expect suspend fun loadImage(source: ImageSource): LoadedImage

/** Writes [crop] (oriented source pixels) of [image] as a JPEG at the panel size and returns it. */
internal expect suspend fun exportCrop(image: LoadedImage, crop: PixelRect, credit: ArtworkCredit?): ExportedImage

/** A screen-sized preview of an exported JPEG. */
internal expect suspend fun loadExportPreview(image: ExportedImage): ImageBitmap

/** Copies [image] into the shared photo library. */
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
 * [regionWidth] by [regionHeight] pixels and stretches it onto the whole panel.
 */
internal fun exportAffine(orientation: ExifOrientation, regionWidth: Int, regionHeight: Int): Affine =
    orientation.rawToOrientedAffine(regionWidth.toDouble(), regionHeight.toDouble()).thenScale(
        sx = FramePanel.WIDTH.toDouble() / orientation.orientedWidth(regionWidth, regionHeight),
        sy = FramePanel.HEIGHT.toDouble() / orientation.orientedHeight(regionWidth, regionHeight),
    )

/** Runs [block], turning any failure but cancellation into a failed [Result]. */
internal inline fun <T> catchingFailure(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}
