package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.ImageBitmap
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import kotlin.coroutines.cancellation.CancellationException

/**
 * The full-size picture behind a preview, as the export reads it: [rawWidth] by [rawHeight] stored pixels that
 * [orientation] turns the right way up. The crop math works in the turned picture, [width] by [height].
 */
internal data class OriginalImage(
    val source: ImageSource,
    val rawWidth: Int,
    val rawHeight: Int,
    val orientation: ExifOrientation,
    /** The size of its file. A photo that was edited on the phone keeps its address, but is another picture. */
    val bytes: Long = 0,
) {
    val width: Int get() = orientation.orientedWidth(rawWidth, rawHeight)
    val height: Int get() = orientation.orientedHeight(rawWidth, rawHeight)

    /** Whether it is a photo with just the panel's pixels: made for the TV already, maybe with a margin of its own. */
    val isMadeForThePanel: Boolean
        get() = source is ImageSource.Local && rawWidth == FramePanel.WIDTH && rawHeight == FramePanel.HEIGHT
}

/**
 * A part of a full-size picture: [rect], in the pixels of [original] once it is turned. It fills the panel, or its
 * [place] inside a [margin]. [isDefault] when it is what the picture is sent as when nobody adjusts it.
 */
internal data class PictureCrop(
    val original: OriginalImage,
    val rect: PixelRect,
    val isDefault: Boolean = false,
    val margin: PaintedMargin? = null,
    /** Where the crop is in the editor, for one with a [margin]: whole pixels do not lead back to just there. */
    val state: CropState? = null,
) {
    /** Where on the panel the part goes. */
    val place: PixelRect get() = margin?.place ?: WholePanel
}

/**
 * A picture opened for the editor: a [preview] to draw, smaller and already the right way up, and its [original]. The
 * [smaller] copies are each half the size of the one before, starting from the preview.
 */
internal class LoadedImage(
    val preview: ImageBitmap,
    val original: OriginalImage,
    private val smaller: List<ImageBitmap> = emptyList(),
) {
    private val content = if (original.isMadeForThePanel) {
        PixelRect(0, 0, original.width, original.height)
    } else {
        contentInsideBorders(preview.grid()).scaledTo(original.width, original.height, preview.width, preview.height)
    }

    /** Where the crop may go and where it starts, for the editor, for Reset and for a picture sent as it is. */
    val geometry: CropGeometry = geometryAround(margin = 0)

    private val withMargin = MarginWidth.entries.associateWith { geometryAround(it.pixels) }

    /**
     * The same with a margin of [width], or without one for null. Asked again it is the same instance, which a gesture
     * that is under way holds on to.
     */
    fun geometryWith(width: MarginWidth?): CropGeometry = withMargin[width] ?: geometry

    /**
     * What to draw when the whole picture is [width] pixels wide: the smallest copy that has as many. Android skips
     * pixels to draw a picture at less than half its size, and the fine lines of a print turn into false stripes.
     */
    fun copyFor(width: Int): ImageBitmap = smaller.lastOrNull { it.width >= width } ?: preview

    private fun geometryAround(margin: Int) = CropGeometry(original.width, original.height, content, margin)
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

/** This picture turned another quarter to the right. */
internal expect suspend fun LoadedImage.turnedRight(): LoadedImage

/** Writes [crop] in its margin as a JPEG at the panel size. Throws a [PictureProblem]. See [ExportLibrary.fileFor]. */
internal expect suspend fun exportCrop(crop: PictureCrop): ExportedImage

/** [crop] of this picture, with its margin, as the editor shows it, for the app's image loader. */
internal expect fun LoadedImage.cropPreview(crop: PictureCrop): Any

/** Copies [image] into the shared photo library. Throws a [PictureProblem]. */
internal expect suspend fun saveToPhotos(image: ExportedImage)

/** Which raw pixels to decode for a crop, and the decoder sample size that keeps it as wide as it goes on the panel. */
internal data class ExportPlan(val rawRect: PixelRect, val sampleSize: Int)

/**
 * The [ExportPlan] for [crop], given in oriented pixels of a raw [rawWidth] by [rawHeight] image, when it goes on the
 * panel [panelWidth] pixels wide.
 */
internal fun planExport(
    crop: PixelRect,
    orientation: ExifOrientation,
    rawWidth: Int,
    rawHeight: Int,
    panelWidth: Int,
): ExportPlan = ExportPlan(
    rawRect = orientation.orientedToRaw(crop, rawWidth, rawHeight),
    sampleSize = largestSampleSizeKeeping(crop.width, panelWidth),
)

/**
 * The affine transform (as in [ExifOrientation.rawToOrientedAffine]) that orients a decoded raw region of
 * [regionWidth] by [regionHeight] pixels and stretches it onto [place].
 */
internal fun placeAffine(orientation: ExifOrientation, regionWidth: Int, regionHeight: Int, place: PixelRect): Affine =
    orientation.rawToOrientedAffine(regionWidth.toDouble(), regionHeight.toDouble()).thenScale(
        sx = place.width.toDouble() / orientation.orientedWidth(regionWidth, regionHeight),
        sy = place.height.toDouble() / orientation.orientedHeight(regionWidth, regionHeight),
    ).thenMove(place.left.toDouble(), place.top.toDouble())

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
