package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import kotlin.math.min
import kotlin.math.roundToInt

private const val PERCENT = 100

/** Under this much of the picture left on the TV, the artwork's screen says so. */
private const val LARGE_CUT_PERCENT = 60

/**
 * The title as the app shows it. Museums put a title they gave themselves in square brackets ("[Landscape]"); the
 * museum's exact words stay in the details and in the credit.
 */
internal val Artwork.shownTitle: String
    get() {
        val inner = title.trim().removeSurrounding("[", "]")
        return if (inner.isBlank() || '[' in inner || ']' in inner) title else inner
    }

/** Who made it and when. For some sources the first part is the whole credit their licence asks for. */
internal val Artwork.byline: String get() = listOf(artist, date).filter { it.isNotBlank() }.joinToString(", ")

/** The picture in words, for a screen reader. */
internal val Artwork.spokenName: String get() = "$shownTitle by $artist"

/** The part of a picture of [aspect] (width over height) that is left when it fills the TV, in percent. */
internal fun percentOnTv(aspect: Float): Int =
    (min(aspect / PANEL_ASPECT, PANEL_ASPECT / aspect) * PERCENT).roundToInt()

/** The warning for a picture the TV cuts a lot from, or null when it keeps most of it. */
internal fun cropNote(aspect: Float): String? = percentOnTv(aspect)
    .takeIf { it < LARGE_CUT_PERCENT }
    ?.let { "The TV shows $it% of this picture. Adjust it to choose which part." }
