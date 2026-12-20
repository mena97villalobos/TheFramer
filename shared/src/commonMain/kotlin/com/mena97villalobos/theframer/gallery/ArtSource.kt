package com.mena97villalobos.theframer.gallery

private const val PUBLIC_DOMAIN_MARK = "Public Domain Mark 1.0"
private const val CC0 = "CC0 1.0 Universal (public domain)"

/** A museum the gallery reads from. Every image it offers is free to use: CC0 or public domain. */
enum class ArtSource(
    /** Short name, for the source picker. */
    val label: String,
    /** Full name for credits and the gallery's subtitle. */
    val creditName: String,
    val license: String,
) {
    Met("The Met", "The Metropolitan Museum of Art, Open Access", CC0),
    Cleveland("Cleveland", "The Cleveland Museum of Art, Open Access", CC0),
    Rijksmuseum("Rijksmuseum", "Rijksmuseum, Amsterdam", PUBLIC_DOMAIN_MARK),
    Chicago("Chicago", "Art Institute of Chicago", CC0),
    Nga("NGA", "National Gallery of Art, Washington", CC0),
    Smk("SMK", "SMK, National Gallery of Denmark", PUBLIC_DOMAIN_MARK),
    Smithsonian("Smithsonian", "Smithsonian Open Access", CC0),
}
