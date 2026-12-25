package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.MetCuratedArtworks
import com.mena97villalobos.theframer.gallery.NgaCuratedArtworks
import com.mena97villalobos.theframer.gallery.RijksmuseumCuratedArtworks
import kotlin.random.Random

/** Width over height from which a picture counts as wide: it keeps about three quarters of itself on the 16:9 TV. */
private const val WIDE_ENOUGH = 1.3f

/** Fewer pixels across than this look soft on the 3840 pixels of the TV. */
private const val SHARP_ENOUGH = 2560

/**
 * Any number does; this one gives the first days of the release its quietest landscapes. Changing it, or the list of
 * pictures, changes which one falls on which day.
 */
private const val ORDER_SEED = 3857

/** Height, then width, as museums write a size: "81.3 x 101.6 cm (32 x 40 in.)". A third number is the depth. */
private val SizeInCentimetres =
    Regex("""(\d+(?:\.\d+)?)\s*[x×]\s*(\d+(?:\.\d+)?)(?:\s*[x×]\s*\d+(?:\.\d+)?)?\s*cm""")

/** The famous paintings whose records are in the app itself, so that choosing one needs no network. */
internal val paintingsInTheApp: List<Artwork> by lazy {
    NgaCuratedArtworks.artworks + MetCuratedArtworks.artworks + RijksmuseumCuratedArtworks.paintings
}

/**
 * The pictures Home shows on [epochDay]: the day's own first, then the ones "Show another" goes through. Only wide
 * ones, since the TV crops the others hard, and none that would look soft on it.
 *
 * The first depends on the day alone, so it is the same all day, and none comes back before each had its day. The
 * others are mixed anew every day, so that going through them does not give tomorrow's away.
 */
internal fun picturesOfTheDay(pictures: List<Artwork>, epochDay: Long): List<Artwork> {
    val wide = pictures.distinctBy { it.key }
        .filter { (it.widthOverHeight() ?: 0f) >= WIDE_ENOUGH && (it.width == 0 || it.width >= SHARP_ENOUGH) }
    if (wide.isEmpty()) return emptyList()
    val today = wide.shuffled(Random(ORDER_SEED))[epochDay.mod(wide.size)]
    return listOf(today) + (wide - today).shuffled(Random(epochDay))
}

/** The picture on Home, and whether it is the day's own or one that "Show another" stepped to. */
internal data class ShownPicture(val artwork: Artwork, val isTheDays: Boolean) {
    /** What stands over its title, and what a screen reader calls it. */
    val label: String get() = if (isTheDays) "Picture of the day" else "Another picture"

    /** What takes its place while it cannot be fetched. */
    val offlineLine: String
        get() = "${if (isTheDays) "The picture of the day" else "This picture"} needs an internet connection."
}

/** What Home shows after [skips] taps on "Show another": [pictures] in turn, and after the last the day's own again. */
internal fun shownPicture(pictures: List<Artwork>, skips: Int): ShownPicture? {
    if (pictures.isEmpty()) return null
    val place = skips % pictures.size
    return ShownPicture(pictures[place], isTheDays = place == 0)
}

/** This picture's shape: from the image's pixels when the source gives them, else from the work's own size. */
internal fun Artwork.widthOverHeight(): Float? = if (width > 0 && height > 0) {
    width.toFloat() / height
} else {
    SizeInCentimetres.find(dimensions)?.destructured
        ?.let { (high, wide) -> wide.toFloat() / high.toFloat() }
        ?.takeIf { it.isFinite() }
}
