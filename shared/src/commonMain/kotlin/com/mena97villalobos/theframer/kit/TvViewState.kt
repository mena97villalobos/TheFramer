package com.mena97villalobos.theframer.kit

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.Image
import coil3.compose.AsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What is known of the picture in a [TvView], and which way it is shown. */
@Stable
internal class TvViewState {
    /** Shows all of the picture instead of the part that fills the TV. */
    var showsWhole by mutableStateOf(false)

    /** Width over height of the picture; null until a copy of it has come. */
    var shape by mutableStateOf<Float?>(null)
        private set

    /** The part that fills the TV; null until a copy of the picture has come. */
    var crop by mutableStateOf<TvCrop?>(null)
        private set

    /** Whether the picture itself is on the screen, and not only the copy that stands in for it. */
    var isReady by mutableStateOf(false)
        private set

    /** Whether there is a copy of the picture to look at. */
    var isShown by mutableStateOf(false)
        private set

    /** Whether there is none, because the picture did not load. */
    val hasFailed: Boolean get() = pictureFailed && !isShown

    /** Counts the tries, so that each one asks for the picture anew. */
    var attempt by mutableIntStateOf(0)
        private set
    private var pictureFailed by mutableStateOf(false)

    /** The loaded picture, whose crop is still to be worked out. */
    internal var loaded by mutableStateOf<Image?>(null)
        private set

    /** Asks for the picture again after it failed. */
    fun retry() {
        pictureFailed = false
        attempt++
    }

    /** The copy that stands in is small, and there only for a moment: its shape is enough. */
    internal fun onStandIn(phase: AsyncImagePainter.State) {
        val image = (phase as? AsyncImagePainter.State.Success)?.result?.image ?: return
        if (crop == null && image.width > 0 && image.height > 0) {
            shape = image.width.toFloat() / image.height
            crop = tvCrop(image.width, image.height)
        }
        isShown = true
    }

    internal fun onPicture(phase: AsyncImagePainter.State) {
        if (phase is AsyncImagePainter.State.Success) loaded = phase.result.image
        if (phase is AsyncImagePainter.State.Error) pictureFailed = true
    }

    /** Works out the crop of the [loaded] picture, off the main thread, and only then shows it. */
    internal suspend fun measure() {
        val image = loaded ?: return
        if (image.height > 0) shape = image.width.toFloat() / image.height
        crop = withContext(Dispatchers.Default) {
            pixelsOf(image)?.let(::tvCrop) ?: tvCrop(image.width, image.height)
        }
        isReady = true
        isShown = true
    }
}
