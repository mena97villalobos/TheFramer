package com.mena97villalobos.theframer.gallery

private const val IIIF = "https://api.nga.gov/iiif"
private const val WORKS_URL = "https://www.nga.gov/artworks"

/** The list of [ngaDrawing]s: 7,760 landscape works, chosen from the museum's open data. */
internal const val NGA_DRAWINGS_LIST = "nga-works-on-paper.json"

/**
 * A drawing or print of the National Gallery of Art, Washington. The gallery has no search API, so the list ships with
 * the app; its image server delivers any size, and every work in the list is at least 3840 px wide.
 */
internal fun ngaDrawing(row: BundledRow): Artwork {
    val image = "$IIIF/${row["image"]}/full"
    return Artwork(
        source = ArtSource.NgaDrawings,
        id = row["id"],
        title = row["title"],
        artist = row["artist"],
        date = row["date"],
        medium = row["medium"],
        dimensions = "",
        imageUrl = "$image/!$PANEL_LONG_SIDE,$PANEL_LONG_SIDE/0/default.jpg",
        previewUrl = "$image/!$PREVIEW_WIDTH,$PREVIEW_WIDTH/0/default.jpg",
        thumbnailUrl = "$image/!$THUMBNAIL_WIDTH,$THUMBNAIL_WIDTH/0/default.jpg",
        objectUrl = "$WORKS_URL/${row["id"]}-${row["page"]}",
        width = row.number("width"),
        height = row.number("height"),
    )
}
