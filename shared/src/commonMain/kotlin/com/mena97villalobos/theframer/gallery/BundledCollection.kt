package com.mena97villalobos.theframer.gallery

/** A source whose [works] all ship with the app: only its image server is ever asked. */
internal class BundledCollection(source: ArtSource, private val works: BundledWorks) : PagedCollection(source) {
    override suspend fun load(query: String, batch: Int): ArtPage = ArtPage(works.find(query), hasMore = false)
}

/** The works in [list], a file that ships with the app. */
internal fun bundledWorks(list: String, toArtwork: (BundledRow) -> Artwork): BundledWorks =
    BundledWorks(toArtwork) { readBundledList(list) }
