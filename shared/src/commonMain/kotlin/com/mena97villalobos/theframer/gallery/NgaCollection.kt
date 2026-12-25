package com.mena97villalobos.theframer.gallery

private const val ACCENTED = "àáâãäåāăąçćčďèéêëēėęěìíîïīįñńňòóôõöøōőřśšşťùúûüūůűųýÿžźż"
private const val PLAIN = "aaaaaaaaacccdeeeeeeeeiiiiiinnnoooooooorssstuuuuuuuuyyzzz"

private val accentFolding: Map<Char, Char> = ACCENTED.zip(PLAIN).toMap()

/** [text] in lower case with Latin accents removed, so "Königstein" matches "konigstein". */
internal fun folded(text: String): String =
    text.lowercase().map { accentFolding[it] ?: it }.joinToString("").replace("æ", "ae").replace("œ", "oe")

/**
 * The National Gallery of Art, Washington. It has no search API, so both the featured list and the search come from
 * [artworks], a list checked by hand ([NgaCuratedArtworks]); nothing here touches the network.
 */
class NgaCollection(private val artworks: List<Artwork> = NgaCuratedArtworks.artworks) :
    PagedCollection(ArtSource.Nga) {
    override suspend fun load(query: String, batch: Int): ArtPage {
        val needle = folded(query)
        return ArtPage(artworks.filter { needle in folded(it.title) || needle in folded(it.artist) }, hasMore = false)
    }
}
