package com.mena97villalobos.theframer.gallery

/**
 * One HTTP client and one collection per museum for the whole process, so each collection's in-memory cache outlives
 * the screen: coming back from the editor, a rotation or a theme change shows the list at once.
 */
private val sharedHttp by lazy { createGalleryHttpClient() }

private var smithsonianApiKey: String = ""

/**
 * Sets what the gallery needs from the app before its first use: the Smithsonian Open Access key (api.data.gov).
 * Blank leaves the Smithsonian out of the picker.
 */
fun configureGallery(smithsonianApiKey: String) {
    com.mena97villalobos.theframer.gallery.smithsonianApiKey = smithsonianApiKey
}

private val collections: Map<ArtSource, ArtCollection> by lazy {
    (firstCollections() + moreCollections()).associateBy { it.source }
}

private fun firstCollections(): List<ArtCollection> = listOfNotNull(
    MetClient(sharedHttp),
    ClevelandClient(sharedHttp),
    RijksmuseumClient(sharedHttp),
    ChicagoClient(sharedHttp),
    NgaCollection(),
    MetClient(sharedHttp, featuredIds = emptyList(), scope = MetScope.Photographs),
    ChicagoClient(sharedHttp, scope = ChicagoScope.Photographs),
    NasaClient(sharedHttp),
    WellcomeClient(sharedHttp),
    // SmkClient is left out while api.smk.dk accepts no connections (2026-12-20). Add it back here when it answers.
    smithsonianApiKey.takeIf { it.isNotBlank() }?.let { SmithsonianClient(sharedHttp, it) },
)

private fun moreCollections(): List<ArtCollection> = emptyList()

/** The sources the gallery offers, in picker order. */
internal fun availableSources(): List<ArtSource> = ArtSource.entries.filter { it in collections }

/** The kinds that have at least one source, in the order their chips stand. */
internal fun availableKinds(): List<GalleryKind> = availableSources().map { it.kind }.distinct().sorted()

internal fun collectionFor(source: ArtSource): ArtCollection = collections.getValue(source)
