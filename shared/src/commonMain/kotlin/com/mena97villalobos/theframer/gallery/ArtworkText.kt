package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.shownTitle

/** Under this much of the picture left on the TV, the artwork's screen says so. */
private const val LARGE_CUT_PERCENT = 60
private const val ALL_PERCENT = 100

/** The title as the app shows it. The source's exact words stay in the details and in the credit. */
internal val Artwork.shownTitle: String get() = shownTitle(title)

/** Who made it and when. For some sources the first part is the whole credit their licence asks for. */
internal val Artwork.byline: String get() = listOf(artist, date).filter { it.isNotBlank() }.joinToString(", ")

/** The picture in words, for a screen reader. Not every source knows the artist. */
internal val Artwork.spokenName: String get() = if (artist.isBlank()) shownTitle else "$shownTitle by $artist"

/**
 * What to search for to find more by the same artist. Null when nobody knows one, and for a picture from space, where
 * the line names everybody who asks for credit.
 */
internal val Artwork.artistQuery: String?
    get() = artist.substringBefore(" (").substringBefore(",").trim().takeIf { name ->
        name.isNotEmpty() && source.kind != GalleryKind.Space && !name.startsWith("Unknown", ignoreCase = true)
    }

/**
 * How much of a picture the TV shows, given in [percent]: said when it cuts a lot, and [always] while the whole picture
 * is on the screen and there is something to compare. Null when there is nothing to say.
 */
internal fun cropNote(percent: Int, always: Boolean = false): String? = when {
    percent >= ALL_PERCENT -> "The TV shows all of this picture.".takeIf { always }

    always || percent < LARGE_CUT_PERCENT ->
        "The TV shows $percent% of this picture. Adjust it to choose which part, or to show all of it in a margin."

    else -> null
}
