package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.compose.AsyncImagePainter

/** How the picture on an artwork's screen is doing, and which way it is shown. */
@Stable
internal class ArtworkPictureState(artwork: Artwork) {
    /** Shows all of the picture instead of the part that fills the TV. */
    var whole by mutableStateOf(false)

    /** Width over height; 0 until a copy of the picture says it, when the source does not. */
    var aspect by mutableFloatStateOf(if (artwork.height > 0) artwork.width.toFloat() / artwork.height else 0f)
        private set

    /** The warning for a picture the TV cuts a lot from; null while its shape is not known. */
    val cropNote: String? get() = if (aspect > 0f) cropNote(aspect) else null

    /** Whether there is no copy of it to look at, because none could be loaded. */
    val failed: Boolean get() = previewFailed && !shown

    /** Counts the tries, so that each one asks for the picture anew. */
    var attempt by mutableIntStateOf(0)
        private set
    private var shown by mutableStateOf(false)
    private var previewFailed by mutableStateOf(false)

    /** A copy of the picture is on the screen: the tile's or the larger one. */
    fun onShow(copy: AsyncImagePainter.State.Success) {
        shown = true
        val image = copy.result.image
        if (image.height > 0) aspect = image.width.toFloat() / image.height
    }

    fun onPreviewFail() {
        previewFailed = true
    }

    fun retry() {
        previewFailed = false
        attempt++
    }
}
