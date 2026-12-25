package com.mena97villalobos.theframer.gallery

/** The first page of the featured set, for a screen that does not page yet. */
internal suspend fun ArtCollection.featured(): GalleryResult<List<Artwork>> = search("")

/** The first page of what matches [query], for a screen that does not page yet. */
internal suspend fun ArtCollection.search(query: String): GalleryResult<List<Artwork>> =
    when (val found = page(query, 0)) {
        is GalleryResult.Success -> GalleryResult.Success(found.value.artworks)
        is GalleryResult.Failure -> found
    }
