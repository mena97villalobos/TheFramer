package com.mena97villalobos.theframer.gallery

private const val IMAGES = "https://tile.loc.gov/image-services/iiif"
private const val COPIES = "https://tile.loc.gov/storage-services/service/pnp"
private const val ITEMS = "https://www.loc.gov/item"

/** The lists of [congressPhotograph]s and [congressMap]s, from the Library's "Free to Use and Reuse" sets. */
internal const val CONGRESS_PHOTOGRAPHS_LIST = "loc-photographs.json"
internal const val CONGRESS_MAPS_LIST = "loc-maps.json"

/** How a scan of the Library's print collection is named: a print's path, and "u" for the uncompressed original. */
private const val MASTER_PREFIX = "master:pnp:"
private const val MASTER_SUFFIX = "u"

internal fun congressPhotograph(row: BundledRow): Artwork = congressWork(ArtSource.LocPhotographs, row)

internal fun congressMap(row: BundledRow): Artwork = congressWork(ArtSource.LocMaps, row)

/**
 * A picture of the Library of Congress. Its site answers an app with a challenge page instead of data, so the lists
 * ship with the app and only the image server is asked. The Library states the rights of each picture in its own
 * words, which travel with it as they are.
 */
private fun congressWork(source: ArtSource, row: BundledRow): Artwork {
    val scan = Scan(row["image"], row.number("width"), row.number("height"), mounted = row["medium"] == PHOTOCHROM)
    return Artwork(
        source = source,
        id = row["id"],
        title = row["title"],
        artist = row["artist"],
        date = row["date"],
        medium = row["medium"],
        dimensions = "",
        imageUrl = scan.full(),
        previewUrl = scan.copy(width = PREVIEW_WIDTH, readyMade = "v"),
        thumbnailUrl = scan.copy(width = THUMBNAIL_WIDTH, readyMade = "r"),
        objectUrl = "$ITEMS/${row["id"]}/",
        license = row["rights"],
        width = scan.usable(scan.width),
        height = scan.usable(scan.height),
    )
}

/** A photograph printed in colour from stones, about 1890 to 1905. The scans show the card it is mounted on. */
private const val PHOTOCHROM = "Photochrom print"

/** The part of a [Scan.mounted] picture that is left without its card, per cent. */
private const val WITHOUT_CARD = 94

/** A picture on the Library's image server ([image], its name there); [mounted] when a card shows around it. */
private class Scan(private val image: String, val width: Int, val height: Int, private val mounted: Boolean) {
    /** What is left of [length] pixels once the card is cut off. */
    fun usable(length: Int): Int = if (mounted) length * WITHOUT_CARD / 100 else length

    /** A request for more pixels than there are is an error on that server: a small scan is asked for as it is. */
    fun full(): String {
        val region = if (mounted) "pct:3,3,$WITHOUT_CARD,$WITHOUT_CARD" else "full"
        val size = if (usable(width) >= PANEL_LONG_SIDE) "$PANEL_LONG_SIDE," else "full"
        return "$IMAGES/$image/$region/$size/0/default.jpg"
    }

    /** A copy about [width] px wide. The server makes none of a master scan, which has [readyMade] ones instead. */
    fun copy(width: Int, readyMade: String): String {
        if (!image.startsWith(MASTER_PREFIX)) return "$IMAGES/$image/full/$width,/0/default.jpg"
        val path = image.removePrefix(MASTER_PREFIX).removeSuffix(MASTER_SUFFIX).replace(':', '/')
        return "$COPIES/$path$readyMade.jpg"
    }
}
