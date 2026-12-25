package com.mena97villalobos.theframer.gallery

import kotlinx.serialization.Serializable

/** Where the gallery opens: a kind, and a search to run at once when [query] is not blank. */
@Serializable
data class GalleryStart(val kind: GalleryKind = GalleryKind.Paintings, val query: String = "")

internal sealed interface GalleryContent {
    data object Loading : GalleryContent

    data class Loaded(val artworks: List<Artwork>) : GalleryContent

    data class Failed(val error: GalleryError) : GalleryContent
}

/**
 * What to load from [source]: its featured paintings when [query] is blank, otherwise a search. [attempt] makes a
 * retry a new request.
 */
internal data class GalleryRequest(val source: ArtSource = ArtSource.Met, val query: String = "", val attempt: Int = 0)

internal suspend fun ArtCollection.load(request: GalleryRequest): GalleryContent {
    val result = if (request.query.isBlank()) featured() else search(request.query)
    return when (result) {
        is GalleryResult.Success -> GalleryContent.Loaded(result.value)
        is GalleryResult.Failure -> GalleryContent.Failed(result.error)
    }
}

internal fun GalleryError.message(source: ArtSource): String = when (this) {
    GalleryError.Network -> "Could not reach ${source.creditName}. Check the connection and try again."
    GalleryError.Timeout -> "${source.creditName} took too long to answer. Try again."
    GalleryError.Server -> "${source.creditName} is not answering right now."
    GalleryError.Busy -> "${source.creditName} was asked too often. Try again in a minute."
    GalleryError.Malformed -> "${source.creditName} sent something the app could not read."
}
