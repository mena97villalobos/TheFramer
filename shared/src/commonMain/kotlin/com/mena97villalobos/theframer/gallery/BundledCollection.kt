package com.mena97villalobos.theframer.gallery

/**
 * A source whose featured works ship with the app ([works]). Without a [search], a query is answered from them alone
 * and only the source's image server is ever asked.
 *
 * With one, a query finds the works in the app first and then what the source itself has: some of these searches take
 * most of a minute, so the app's own matches are a batch of their own that does not wait for them, and [limitMillis]
 * says how long such a source may take.
 */
internal class BundledCollection(
    source: ArtSource,
    private val works: BundledWorks,
    private val search: (suspend (query: String, batch: Int) -> ArtPage)? = null,
    override val limitMillis: Long = SOURCE_LIMIT_MS,
) : PagedCollection(source) {
    override suspend fun load(query: String, batch: Int): ArtPage {
        val own = works.find(query)
        if (search == null || query.isEmpty()) return ArtPage(own, hasMore = false)
        val ownBatches = if (own.isEmpty()) 0 else 1
        return if (batch < ownBatches) ArtPage(own, hasMore = true) else search(query, batch - ownBatches)
    }
}

/** The works in [list], a file that ships with the app. */
internal fun bundledWorks(list: String, toArtwork: (BundledRow) -> Artwork): BundledWorks =
    BundledWorks(toArtwork) { readBundledList(list) }
