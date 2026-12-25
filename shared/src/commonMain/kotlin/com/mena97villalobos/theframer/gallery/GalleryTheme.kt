package com.mena97villalobos.theframer.gallery

/** A way into the gallery by subject: its [label], and the search that stands for it. */
data class GalleryTheme(val label: String, val start: GalleryStart)

private fun theme(label: String, query: String, kind: GalleryKind = GalleryKind.Paintings): GalleryTheme =
    GalleryTheme(label, GalleryStart(kind, query))

/** Subjects whose words find enough wide pictures in the museums' own searches (counted on 2026-12-25). */
internal val galleryThemes: List<GalleryTheme> = listOf(
    theme("Winter", "winter"),
    theme("Sea", "sea"),
    theme("Night", "moonlight"),
    theme("Mountains", "mountains"),
    theme("Rivers", "river"),
    theme("Flowers", "flowers"),
    theme("Autumn", "autumn"),
    theme("Still life", "still life"),
    theme("Japanese prints", "Hiroshige", GalleryKind.Drawings),
    theme("Birds", "birds", GalleryKind.Drawings),
    theme("Night sky", "Milky Way", GalleryKind.Space),
    theme("Old maps", "map", GalleryKind.Maps),
)

/** The themes whose kind is among [kinds], those of [kind] first. */
internal fun themesFor(kind: GalleryKind, kinds: List<GalleryKind>): List<GalleryTheme> =
    galleryThemes.filter { it.start.kind in kinds }.sortedByDescending { it.start.kind == kind }

/** Whether [request] is this theme, whichever collection it asks. */
internal fun GalleryTheme.isShownBy(request: FeedRequest): Boolean =
    request.kind == start.kind && request.query == start.query

/** This theme's search, in the collection [current] asks when the theme is of the same kind, or in all of them. */
internal fun GalleryTheme.requestFrom(current: FeedRequest): FeedRequest =
    FeedRequest(start.kind, current.source.takeIf { current.kind == start.kind }, start.query)
