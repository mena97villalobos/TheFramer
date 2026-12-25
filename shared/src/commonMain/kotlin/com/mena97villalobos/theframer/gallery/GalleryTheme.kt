package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.gallery.GalleryKind.Drawings
import com.mena97villalobos.theframer.gallery.GalleryKind.Maps
import com.mena97villalobos.theframer.gallery.GalleryKind.Paintings
import com.mena97villalobos.theframer.gallery.GalleryKind.Photographs
import com.mena97villalobos.theframer.gallery.GalleryKind.Space

/**
 * A way into the gallery by subject: its [label], and the search or the collection that stands for it. Its search
 * finds enough in every one of [kinds], so it leaves the gallery in the kind on the screen when that is among them.
 */
data class GalleryTheme(val label: String, val start: GalleryStart, val kinds: Set<GalleryKind> = setOf(start.kind))

private fun theme(label: String, query: String, vararg kinds: GalleryKind): GalleryTheme =
    GalleryTheme(label, GalleryStart(kinds.first(), query), kinds.toSet())

/** Subjects whose words found enough wide pictures when the museums were asked for each on 2026-12-25. */
internal val galleryThemes: List<GalleryTheme> = listOf(
    theme("Winter", "winter", Paintings, Drawings, Photographs),
    theme("Sea", "sea", Paintings, Drawings, Photographs),
    theme("Night", "moonlight", Paintings),
    theme("Mountains", "mountains", Paintings, Drawings, Photographs),
    theme("Rivers", "river", Paintings, Drawings, Photographs),
    theme("Flowers", "flowers", Paintings, Drawings),
    theme("Autumn", "autumn", Paintings),
    theme("Still life", "still life", Paintings),
    theme("Japanese prints", "Hiroshige", Drawings),
    // His plates fill a screen; the word "birds" finds mostly sketches and tall pages.
    theme("Birds", "Audubon", Drawings),
    theme("Nebulae", "nebula", Space),
    theme("Night sky", "Milky Way", Space),
    // No word finds these: their titles name the place, not that it was seen from orbit.
    GalleryTheme("Earth from above", GalleryStart(Space, source = ArtSource.NasaEarth)),
    theme("Old maps", "map", Maps),
)

/** The themes that [sources] can answer, those that work in [kind] first. */
internal fun themesFor(kind: GalleryKind, sources: List<ArtSource>): List<GalleryTheme> = galleryThemes
    .filter { theme -> sources.any { it.kind == theme.start.kind && (theme.start.source ?: it) == it } }
    .sortedByDescending { kind in it.kinds }

/** Whether [request] is this theme, whichever collection it asks. */
internal fun GalleryTheme.isShownBy(request: FeedRequest): Boolean =
    request.kind in kinds && request.query == start.query && (start.source ?: request.source) == request.source

/** What to ask for this theme when [current] is on the screen: the same collection, if it can stay in the kind. */
internal fun GalleryTheme.requestFrom(current: FeedRequest): FeedRequest {
    val stays = current.kind in kinds
    return FeedRequest(
        kind = if (stays) current.kind else start.kind,
        source = start.source ?: current.source.takeIf { stays },
        query = start.query,
    )
}
