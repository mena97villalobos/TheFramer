package com.mena97villalobos.theframer.core

/** Where the picture the fit editor works on comes from. */
sealed interface ImageSource {
    /** A photo the user picked with the Photo Picker: a `content://` URI string. */
    data class Local(val uri: String) : ImageSource

    /** A public-domain painting from the presets gallery, downloaded from [url]. */
    data class Remote(val url: String, val credit: ArtworkCredit) : ImageSource
}

/** The credit line a public-domain artwork carries wherever it is shown. */
data class ArtworkCredit(
    val title: String,
    val artist: String,
    val date: String,
    val source: String,
    val sourceUrl: String,
    val license: String,
)

/** A JPEG the fit editor wrote at the Frame's panel size, ready to send. */
data class ExportedImage(
    val path: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val credit: ArtworkCredit? = null,
)

/** The Samsung The Frame (2026) panel: 16:9 UHD. Everything the editor exports has exactly this size. */
object FramePanel {
    const val WIDTH = 3840
    const val HEIGHT = 2160
}
