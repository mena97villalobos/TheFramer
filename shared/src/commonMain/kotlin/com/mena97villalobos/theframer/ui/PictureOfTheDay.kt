package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.gallery.Artwork
import kotlin.random.Random

/** Width over height from which a picture counts as wide: it keeps about three quarters of itself on the 16:9 TV. */
private const val WIDE_ENOUGH = 1.3f

/** Any number does; changing it, or the list of pictures, changes which one falls on which day. */
private const val ORDER_SEED = 48

/** Height, then width, as museums write a size: "81.3 x 101.6 cm (32 x 40 in.)". A third number is the depth. */
private val SizeInCentimetres =
    Regex("""(\d+(?:\.\d+)?)\s*[x×]\s*(\d+(?:\.\d+)?)(?:\s*[x×]\s*\d+(?:\.\d+)?)?\s*cm""")

/**
 * The pictures Home shows on [epochDay]: the day's own first, then the ones "Show another" goes through. Only wide
 * ones, since the TV crops the others hard.
 *
 * The first depends on the day alone, so it is the same all day, and none comes back before each had its day. The
 * others are mixed anew every day, so that going through them does not give tomorrow's away.
 */
internal fun picturesOfTheDay(pictures: List<Artwork>, epochDay: Long): List<Artwork> {
    val wide = pictures.distinctBy { it.key }.filter { (it.widthOverHeight() ?: 0f) >= WIDE_ENOUGH }
    if (wide.isEmpty()) return emptyList()
    val today = wide.shuffled(Random(ORDER_SEED))[epochDay.mod(wide.size)]
    return listOf(today) + (wide - today).shuffled(Random(epochDay))
}

/** This picture's shape: from the image's pixels when the source gives them, else from the work's own size. */
internal fun Artwork.widthOverHeight(): Float? = if (width > 0 && height > 0) {
    width.toFloat() / height
} else {
    SizeInCentimetres.find(dimensions)?.destructured
        ?.let { (high, wide) -> wide.toFloat() / high.toFloat() }
        ?.takeIf { it.isFinite() }
}
