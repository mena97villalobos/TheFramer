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

/** All of it in one text, for a picture that leaves the app. */
internal fun ArtworkCredit.asText(): String =
    listOf(shownTitle(title), artist, date, source, license, sourceUrl).filter { it.isNotBlank() }.joinToString("\n")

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
    /**
     * Whether the phone noted what it is. Version 0.1.3 and the ones before did not, so nobody can tell whether such an
     * export is a photo or a painting.
     */
    val hasNote: Boolean = true,
    /** How it shows [source]: its turns, crop and margin, as the fit editor wrote them down; null when nobody did. */
    val adjustment: String? = null,
)

/** What the user's own photo is called: it has no title of its own. */
internal const val OWN_PHOTO_TITLE = "Your photo"

/** What an export is called when nothing says what it is. */
internal const val EARLIER_PICTURE_TITLE = "Earlier picture"

/** The name of an export without a title: [hasNote] as in [ExportedImage]. */
internal fun untitledName(hasNote: Boolean): String = if (hasNote) OWN_PHOTO_TITLE else EARLIER_PICTURE_TITLE

/**
 * [title] as the app shows it: museums put a title they gave themselves in square brackets ("[Landscape]"), and NASA
 * writes two hyphens for a pause ("Seagull Nebula -- Running Chicken"). The credit keeps the source's exact words.
 */
internal fun shownTitle(title: String): String {
    val inner = title.trim().removeSurrounding("[", "]")
    val clean = if (inner.isBlank() || '[' in inner || ']' in inner) title else inner
    return clean.replace(" -- ", ": ")
}

/** [title] in the middle of a sentence, where the stand-in for a title is not a name. */
internal fun titleInSentence(title: String): String = when (title) {
    OWN_PHOTO_TITLE -> "your photo"
    EARLIER_PICTURE_TITLE -> "the earlier picture"
    else -> title
}

/** The Samsung The Frame (2026) panel: 16:9 UHD. Everything the editor exports has exactly this size. */
object FramePanel {
    const val WIDTH = 3840
    const val HEIGHT = 2160
}
