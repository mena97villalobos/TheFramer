package com.mena97villalobos.theframer.gallery

internal const val PUBLIC_DOMAIN_MARK = "Public Domain Mark 1.0"
internal const val CC0 = "CC0 1.0 Universal (public domain)"
private const val NASA_GUIDELINES = "NASA media usage guidelines (generally not subject to US copyright)"

/** What a source holds, for the switch above the source picker. */
enum class GalleryKind(
    /** The switch's label, and the noun the screen uses ("Paintings from ..."). */
    val label: String,
    /** The screen's title while this kind is shown. */
    val title: String,
) {
    Paintings("Paintings", "Famous paintings"),
    Photographs("Photographs", "Photographs"),
    Illustrations("Illustrations", "Illustrations"),
}

/**
 * A collection the gallery reads from. Every image from a museum or library is CC0 or public domain; NASA's are
 * published under its media guidelines, which have no per-image rights field (see [Nasa]).
 */
enum class ArtSource(
    /** Short name, for the source picker. */
    val label: String,
    /** Full name for credits and the gallery's subtitle. */
    val creditName: String,
    /** The licence shown with an artwork, unless the artwork carries its own. */
    val license: String,
    val kind: GalleryKind = GalleryKind.Paintings,
) {
    Met("The Met", "The Metropolitan Museum of Art, Open Access", CC0),
    Cleveland("Cleveland", "The Cleveland Museum of Art, Open Access", CC0),
    Rijksmuseum("Rijksmuseum", "Rijksmuseum, Amsterdam", PUBLIC_DOMAIN_MARK),
    Chicago("Chicago", "Art Institute of Chicago", CC0),
    Nga("NGA", "National Gallery of Art, Washington", CC0),
    Smk("SMK", "SMK, National Gallery of Denmark", PUBLIC_DOMAIN_MARK),
    Smithsonian("Smithsonian", "Smithsonian Open Access", CC0),
    MetPhotographs("The Met", "The Metropolitan Museum of Art, Open Access", CC0, GalleryKind.Photographs),
    ChicagoPhotographs("Chicago", "Art Institute of Chicago", CC0, GalleryKind.Photographs),

    /**
     * NASA's images are generally not subject to US copyright, but the API has no rights field, and a few items
     * credit a partner agency or a photographer. Records whose text claims a copyright are dropped.
     */
    Nasa("NASA", "NASA Image and Video Library", NASA_GUIDELINES, GalleryKind.Photographs),
    Wellcome("Wellcome", "Wellcome Collection", PUBLIC_DOMAIN_MARK, GalleryKind.Illustrations),
}
