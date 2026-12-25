package com.mena97villalobos.theframer.gallery

import kotlinx.serialization.Serializable

/**
 * Where the gallery opens: a kind, a search to run at once when [query] is not blank, and one collection when [source]
 * is not null.
 */
@Serializable
data class GalleryStart(
    val kind: GalleryKind = GalleryKind.Paintings,
    val query: String = "",
    val source: ArtSource? = null,
)

/** What takes the place of the pictures, or that there are some. */
internal enum class FeedPhase { Loading, Pictures, NothingFound, NoAnswer, Offline }

/**
 * What the grid shows. Without a connection some lists still answer, from inside the app: finding nothing in those is
 * not the same as nothing found.
 */
internal fun FeedState.phase(online: Boolean): FeedPhase = when {
    artworks.isNotEmpty() -> FeedPhase.Pictures
    asking.isNotEmpty() -> FeedPhase.Loading
    failed.isNotEmpty() && !online -> FeedPhase.Offline
    allFailed -> FeedPhase.NoAnswer
    else -> FeedPhase.NothingFound
}
