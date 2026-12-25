package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.shownTitle

/** Under this much of the picture left on the TV, the artwork's screen says so. */
private const val LARGE_CUT_PERCENT = 60

/** The title as the app shows it. The source's exact words stay in the details and in the credit. */
internal val Artwork.shownTitle: String get() = shownTitle(title)

/** Who made it and when. For some sources the first part is the whole credit their licence asks for. */
internal val Artwork.byline: String get() = listOf(artist, date).filter { it.isNotBlank() }.joinToString(", ")

/** The picture in words, for a screen reader. Not every source knows the artist. */
internal val Artwork.spokenName: String get() = if (artist.isBlank()) shownTitle else "$shownTitle by $artist"

/** The warning for a picture the TV cuts a lot from, given the [percent] it shows; null when that is most of it. */
internal fun cropNote(percent: Int): String? =
    "The TV shows $percent% of this picture. Adjust it to choose which part.".takeIf { percent < LARGE_CUT_PERCENT }
