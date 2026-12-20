package com.mena97villalobos.theframer.gallery

/**
 * One HTTP client and one collection per museum for the whole process, so each collection's in-memory cache outlives
 * the screen: coming back from the editor, a rotation or a theme change shows the list at once.
 */
private val sharedHttp by lazy { createGalleryHttpClient() }

private val collections: Map<ArtSource, ArtCollection> by lazy {
    listOf<ArtCollection>(
        MetClient(sharedHttp),
    ).associateBy { it.source }
}

/** The museums the gallery offers, in picker order. */
internal fun availableSources(): List<ArtSource> = ArtSource.entries.filter { it in collections }

internal fun collectionFor(source: ArtSource): ArtCollection = collections.getValue(source)
