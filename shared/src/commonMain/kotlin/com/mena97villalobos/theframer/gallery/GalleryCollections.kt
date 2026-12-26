package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private var smithsonianApiKey: String = ""

/** The app's version, for the sources that want to know who asks. */
internal var appVersion: String = "dev"
    private set

/**
 * Sets what the gallery needs from the app before its first use: the Smithsonian Open Access key (api.data.gov), where
 * blank leaves the Smithsonian out of the picker, and the app's [version]. The collections are built right away, away
 * from the main thread, so that no screen waits for their HTTP client.
 */
fun configureGallery(smithsonianApiKey: String, version: String) {
    appVersion = version
    com.mena97villalobos.theframer.gallery.smithsonianApiKey = smithsonianApiKey
    CoroutineScope(Dispatchers.Default).launch { availableSources() }
}

/**
 * One collection per source for the whole process, so that what each one remembers outlives the screen: coming back
 * from the editor, a rotation or a theme change shows the list at once.
 */
private val collections: Map<ArtSource, ArtCollection> by lazy {
    (firstCollections() + moreCollections()).associateBy { it.source }
}

private fun firstCollections(): List<ArtCollection> = listOfNotNull(
    MetClient(galleryHttp),
    ClevelandClient(galleryHttp),
    RijksmuseumClient(galleryHttp),
    ChicagoClient(galleryHttp),
    NgaCollection(),
    ClevelandClient(galleryHttp, ClevelandScope.Drawings),
    ChicagoClient(galleryHttp, ChicagoScope.Drawings),
    RijksmuseumClient(galleryHttp, RijksmuseumScope.Prints),
    MetClient(galleryHttp, MetScope.Photographs),
    ChicagoClient(galleryHttp, ChicagoScope.Photographs),
    ClevelandClient(galleryHttp, ClevelandScope.Photographs),
    NasaClient(galleryHttp),
    WellcomeClient(galleryHttp),
    // SmkClient is left out while api.smk.dk accepts no connections (2026-12-25). Add it back here when it answers.
    smithsonianApiKey.takeIf { it.isNotBlank() }?.let { SmithsonianClient(galleryHttp, it) },
)

private fun moreCollections(): List<ArtCollection> = listOf(
    MiaClient(galleryHttp),
    CommonsClient(galleryHttp, CommonsScope.Paintings),
    CommonsClient(galleryHttp, CommonsScope.Photographs),
    CommonsClient(galleryHttp, CommonsScope.Maps),
    BundledCollection(ArtSource.NgaDrawings, bundledWorks(NGA_DRAWINGS_LIST, ::ngaDrawing)),
    BundledCollection(ArtSource.Fng, bundledWorks(FINNISH_PAINTINGS_LIST, ::finnishPainting)),
    BundledCollection(
        ArtSource.Eso,
        bundledWorks(ESO_LIST, ::esoPicture),
        AstronomyArchive.eso(galleryHttp)::search,
        limitMillis = ESO_LIMIT_MS,
    ),
    BundledCollection(
        ArtSource.EsaSpace,
        bundledWorks(ESA_LIST, ::esaPicture),
        AstronomyArchive.webb(galleryHttp)::search,
    ),
    BundledCollection(ArtSource.NasaEarth, bundledWorks(EARTH_LIST, ::earthPicture), NasaEarth(galleryHttp)::search),
    BundledCollection(ArtSource.LocPhotographs, bundledWorks(CONGRESS_PHOTOGRAPHS_LIST, ::congressPhotograph)),
    BundledCollection(ArtSource.LocMaps, bundledWorks(CONGRESS_MAPS_LIST, ::congressMap)),
)

/** The sources the gallery offers, in picker order. */
internal fun availableSources(): List<ArtSource> = ArtSource.entries.filter { it in collections }

/** The kinds that have at least one source, in the order their chips stand. */
internal fun availableKinds(): List<GalleryKind> = availableSources().map { it.kind }.distinct().sorted()

internal fun collectionFor(source: ArtSource): ArtCollection = collections.getValue(source)
