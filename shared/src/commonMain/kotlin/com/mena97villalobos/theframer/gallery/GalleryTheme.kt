package com.mena97villalobos.theframer.gallery

/** A way into the gallery by subject: its [label], and the search that stands for it. */
data class GalleryTheme(val label: String, val start: GalleryStart)

private fun paintings(label: String, query: String = label.lowercase()): GalleryTheme =
    GalleryTheme(label, GalleryStart(query = query))

/** Subjects whose words find enough wide pictures in the museums' own searches (counted on 2026-12-25). */
internal val galleryThemes: List<GalleryTheme> = listOf(
    paintings("Winter"),
    paintings("Sea"),
    paintings("Night", query = "moonlight"),
    paintings("Mountains"),
    paintings("Rivers", query = "river"),
    paintings("Flowers"),
    paintings("Autumn"),
    paintings("Spring"),
    paintings("Still life"),
    paintings("Birds"),
)
