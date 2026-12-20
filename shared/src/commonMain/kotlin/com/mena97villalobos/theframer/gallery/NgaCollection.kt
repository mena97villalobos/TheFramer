package com.mena97villalobos.theframer.gallery

private const val ACCENTED = "àáâãäåāăąçćčďèéêëēėęěìíîïīįñńňòóôõöøōőřśšşťùúûüūůűųýÿžźż"
private const val PLAIN = "aaaaaaaaacccdeeeeeeeeiiiiiinnnoooooooorssstuuuuuuuuyyzzz"

private val accentFolding: Map<Char, Char> = ACCENTED.zip(PLAIN).toMap()

/** [text] in lower case with Latin accents removed, so "Königstein" matches "konigstein". */
private fun folded(text: String): String =
    text.lowercase().map { accentFolding[it] ?: it }.joinToString("").replace("æ", "ae").replace("œ", "oe")

/**
 * The National Gallery of Art, Washington. It has no search API, so both the featured list and the search come from
 * [artworks], a list checked by hand ([NgaCuratedArtworks]); nothing here touches the network.
 */
class NgaCollection(private val artworks: List<Artwork> = NgaCuratedArtworks.artworks) : ArtCollection {
    override val source: ArtSource = ArtSource.Nga

    override suspend fun featured(): GalleryResult<List<Artwork>> = GalleryResult.Success(artworks)

    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val needle = folded(query.trim())
        if (needle.isEmpty()) return GalleryResult.Success(emptyList())
        val matches = artworks.filter { needle in folded(it.title) || needle in folded(it.artist) }
        return GalleryResult.Success(matches.take(GALLERY_SEARCH_LIMIT))
    }
}
