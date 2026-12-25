package com.mena97villalobos.theframer.gallery

private const val SITE = "https://kokoelma.kansallisgalleria.fi"

/** The list of [finnishPainting]s, chosen from the gallery's open dataset. */
internal const val FINNISH_PAINTINGS_LIST = "fng-paintings.json"

/** The copies the image server has, by their long side. */
private const val LARGEST_COPY = 4000
private const val PREVIEW_COPY = 1000
private const val SMALL_COPY = 500

/**
 * A painting of the Finnish National Gallery. Its search asks for a key, so the list ships with the app and only its
 * image server is asked. That server has no 3840 px copy. The 4000 px one is taken, although it enlarges the
 * originals photographed at 3543 px a little.
 */
internal fun finnishPainting(row: BundledRow): Artwork {
    fun copy(longSide: Int) = "$SITE/media-assets/1/jpg/$longSide/${row["image"]}.jpg"
    return Artwork(
        source = ArtSource.Fng,
        id = row["id"],
        title = row["title"],
        artist = row["artist"],
        date = row["date"],
        medium = row["medium"],
        dimensions = "",
        imageUrl = copy(LARGEST_COPY),
        previewUrl = copy(PREVIEW_COPY),
        thumbnailUrl = copy(SMALL_COPY),
        objectUrl = "$SITE/en/object/${row["id"]}",
        width = row.number("width"),
        height = row.number("height"),
    )
}
