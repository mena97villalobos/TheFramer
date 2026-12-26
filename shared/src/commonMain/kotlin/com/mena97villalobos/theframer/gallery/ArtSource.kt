package com.mena97villalobos.theframer.gallery

internal const val PUBLIC_DOMAIN_MARK = "Public Domain Mark 1.0"
internal const val PUBLIC_DOMAIN = "Public domain"
internal const val CC0 = "CC0 1.0 Universal (public domain)"

/**
 * The licence asks for the credit, a link to its text and a note that the picture was changed. The app crops every
 * picture or puts a margin around it, so the note is always true; the credit is the artwork's artist line.
 */
internal const val CC_BY_4 = "CC BY 4.0 (creativecommons.org/licenses/by/4.0), cropped or framed"
private const val NASA_GUIDELINES = "NASA media usage guidelines (generally not subject to US copyright)"
private const val LIBRARY_OF_CONGRESS_STATEMENT = "No known restrictions on publication"

/** What a source holds, for the row of kinds above the grid. */
enum class GalleryKind(
    /** The kind's chip. */
    val label: String,
    /** The kind's full name. */
    val title: String,
) {
    Paintings("Paintings", "Famous paintings"),
    Drawings("Drawings", "Drawings and prints"),
    Photographs("Photos", "Photographs"),
    Space("Space", "Space and Earth"),
    Maps("Maps", "Maps and panoramas"),
}

/**
 * A collection the gallery reads from, in picker order: the first one of a kind is the one that opens. Every image is
 * free to use. Most are CC0 or in the public domain; ESO's and ESA's are CC BY 4.0, NASA's are published under its
 * media guidelines (see [Nasa]) and the Library of Congress gives its own statement with each picture.
 *
 * The names are written into the artworks saved on the phone: add new ones, never rename or remove one.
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
    Mia("Minneapolis", "Minneapolis Institute of Art", PUBLIC_DOMAIN),
    Fng("Finland", "Finnish National Gallery", CC0),
    CommonsPaintings("Commons", "Wikimedia Commons", PUBLIC_DOMAIN),
    Smk("SMK", "SMK, National Gallery of Denmark", PUBLIC_DOMAIN_MARK),
    Smithsonian("Smithsonian", "Smithsonian Open Access", CC0),

    ClevelandDrawings("Cleveland", "The Cleveland Museum of Art, Open Access", CC0, GalleryKind.Drawings),
    NgaDrawings("NGA", "National Gallery of Art, Washington", CC0, GalleryKind.Drawings),
    ChicagoDrawings("Chicago", "Art Institute of Chicago", CC0, GalleryKind.Drawings),
    RijksmuseumPrints("Rijksmuseum", "Rijksmuseum, Amsterdam", PUBLIC_DOMAIN_MARK, GalleryKind.Drawings),
    Wellcome("Wellcome", "Wellcome Collection", PUBLIC_DOMAIN_MARK, GalleryKind.Drawings),

    CommonsPhotographs("Commons", "Wikimedia Commons", PUBLIC_DOMAIN, GalleryKind.Photographs),
    LocPhotographs("Congress", "Library of Congress", LIBRARY_OF_CONGRESS_STATEMENT, GalleryKind.Photographs),
    MetPhotographs("The Met", "The Metropolitan Museum of Art, Open Access", CC0, GalleryKind.Photographs),
    ChicagoPhotographs("Chicago", "Art Institute of Chicago", CC0, GalleryKind.Photographs),
    ClevelandPhotographs("Cleveland", "The Cleveland Museum of Art, Open Access", CC0, GalleryKind.Photographs),

    /** The credit each picture asks for is its artist line. */
    Eso("ESO", "European Southern Observatory", CC_BY_4, GalleryKind.Space),

    /** The credit each picture asks for is its artist line. */
    EsaSpace("Webb & Hubble", "ESA/Webb and ESA/Hubble", CC_BY_4, GalleryKind.Space),
    NasaEarth("NASA Earth", "NASA Image and Video Library, Earth from orbit", NASA_GUIDELINES, GalleryKind.Space),

    /**
     * NASA's images are generally not subject to US copyright, but the API has no rights field, and a few items
     * credit a partner agency or a photographer. Records whose text claims a copyright are dropped.
     */
    Nasa("NASA", "NASA Image and Video Library", NASA_GUIDELINES, GalleryKind.Space),

    LocMaps("Congress", "Library of Congress", LIBRARY_OF_CONGRESS_STATEMENT, GalleryKind.Maps),
    CommonsMaps("Commons", "Wikimedia Commons", PUBLIC_DOMAIN, GalleryKind.Maps),
}
