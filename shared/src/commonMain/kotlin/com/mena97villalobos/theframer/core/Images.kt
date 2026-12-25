package com.mena97villalobos.theframer.core

import kotlinx.serialization.Serializable

/** Where the picture the fit editor works on comes from. */
@Serializable
sealed interface ImageSource {
    /**
     * The user's own picture: a `content://` URI string for a photo picked with the Photo Picker, a `file://` one for
     * the app's copy of a picture another app shared.
     */
    @Serializable
    data class Local(val uri: String) : ImageSource

    /** A public-domain painting from the presets gallery, downloaded from [url]. */
    @Serializable
    data class Remote(val url: String, val credit: ArtworkCredit) : ImageSource
}

/** The credit line a public-domain artwork carries wherever it is shown. */
@Serializable
data class ArtworkCredit(
    val title: String,
    val artist: String,
    val date: String,
    val source: String,
    val sourceUrl: String,
    val license: String,
)

/** A JPEG the fit editor wrote at the Frame's panel size, ready to send. */
@Serializable
data class ExportedImage(
    val path: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val credit: ArtworkCredit? = null,
    /** When it was exported, in milliseconds since 1970; 0 when not known. */
    val savedAtMillis: Long = 0,
    /** The picture it was made from, when that can be opened again to adjust it. */
    val source: ImageSource? = null,
)

/** What the user's own photo is called: it has no title of its own. */
internal const val OWN_PHOTO_TITLE = "Your photo"

/**
 * [title] as the app shows it: museums put a title they gave themselves in square brackets ("[Landscape]"), and NASA
 * writes two hyphens for a pause ("Seagull Nebula -- Running Chicken"). The credit keeps the source's exact words.
 */
internal fun shownTitle(title: String): String {
    val inner = title.trim().removeSurrounding("[", "]")
    val clean = if (inner.isBlank() || '[' in inner || ']' in inner) title else inner
    return clean.replace(" -- ", ": ")
}

/** [title] in the middle of a sentence, where the stand-in for an untitled photo is not a name. */
internal fun titleInSentence(title: String): String = if (title == OWN_PHOTO_TITLE) "your photo" else title

/** The Samsung The Frame (2026) panel: 16:9 UHD. Everything the editor exports has exactly this size. */
object FramePanel {
    const val WIDTH = 3840
    const val HEIGHT = 2160
}
