package com.mena97villalobos.theframer.gallery

internal sealed interface GalleryContent {
    data object Loading : GalleryContent

    data class Loaded(val artworks: List<Artwork>) : GalleryContent

    data class Failed(val error: GalleryError) : GalleryContent
}

/** What to load: the curated list when [query] is blank, otherwise a search. [attempt] makes a retry a new request. */
internal data class GalleryRequest(val query: String = "", val attempt: Int = 0)

internal suspend fun MetClient.load(request: GalleryRequest): GalleryContent {
    val result = if (request.query.isBlank()) artworks(CuratedArtworks.ids) else search(request.query)
    return when (result) {
        is GalleryResult.Success -> GalleryContent.Loaded(result.value)
        is GalleryResult.Failure -> GalleryContent.Failed(result.error)
    }
}

internal fun GalleryError.message(): String = when (this) {
    GalleryError.Network -> "Could not reach The Met. Check the connection and try again."
    GalleryError.Timeout -> "The Met took too long to answer. Try again."
    GalleryError.Server -> "The Met's collection service is not answering right now."
    GalleryError.Malformed -> "The Met sent something the app could not read."
}
