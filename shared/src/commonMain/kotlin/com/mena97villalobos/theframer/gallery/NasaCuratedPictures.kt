package com.mena97villalobos.theframer.gallery

/** id | title | credit | year | original | thumbnail | preview | width | height */
private const val PICTURES = """
PIA13014 | Soul Nebula | NASA/JPL-Caltech/UCLA | 2010 | orig.jpg | small.jpg | medium.jpg | 6660 | 3482
PIA06193 | The Greatest Saturn Portrait ...Yet | NASA/JPL/Space Science Institute | 2005 | orig.jpg | small.jpg | medium.jpg | 8888 | 4544
PIA08787 | Amazing Andromeda Galaxy | NASA/JPL-Caltech | 2006 | orig.jpg | small.jpg | medium.jpg | 7430 | 2410
PIA03654 | A Cauldron of Stars at the Galaxy Center | NASA/JPL-Caltech | 2006 | orig.jpg | small.jpg | medium.jpg | 7002 | 5050
PIA09178 | Comets Kick up Dust in Helix Nebula | NASA/JPL-Caltech/Univ.of Ariz. | 2007 | orig.jpg | small.jpg | medium.jpg | 4279 | 3559
PIA13111 | Seagull Nebula -- Running with the Big Dog | NASA/JPL-Caltech/UCLA | 2010 | orig.jpg | small.jpg | medium.jpg | 4888 | 2000
PIA09579 | M81 Galaxy is Pretty in Pink | NASA/JPL-Caltech/ESA/Harvard-Smithsonian CfA | 2007 | orig.jpg | small.jpg | medium.jpg | 3180 | 2456
PIA03653 | The Milky Way Center Aglow with Dust | NASA/JPL-Caltech | 2006 | orig.jpg | small.jpg | medium.jpg | 7002 | 5050
PIA21345 | So Far from Home | NASA/JPL-Caltech/Space Science Institute | 2017 | orig.jpg | small.jpg | medium.jpg | 3545 | 1834
PIA14885 | Dragonfish Coming At You in Infrared | NASA/JPL-Caltech/Univ. of Toronto | 2011 | orig.jpg | small.jpg | medium.jpg | 7600 | 5500
PIA13118 | WISE Spies the Tarantula Nebula | NASA/JPL-Caltech/UCLA | 2010 | orig.jpg | small.jpg | medium.jpg | 3760 | 3090
PIA08097 | Eyes in the Sky | NASA/JPL-Caltech/STScI/Vassar | 2006 | orig.jpg | small.jpg | medium.jpg | 2905 | 1486
PIA20357 | The Spider Nebula | NASA/JPL-Caltech/2MASS | 2016 | orig.jpg | small.jpg | medium.jpg | 4165 | 2343
PIA03515 | All Pillars Point to Eta | NASA/JPL-Caltech/University of Colorado Animation: NASA/JPL-Caltech/NOAO/AURA/NSF | 2005 | orig.jpg | small.jpg | medium.jpg | 6614 | 5196
PIA25163 | Andromeda Galaxy Imaged by Herschel, Planck, IRAS, COBE | ESA/NASA/JPL-Caltech/GBT/WSRT/IRAM/C. Clark (STScI) | 2022 | orig.jpg | small.jpg | medium.jpg | 7400 | 4162
PIA17474 | Jewel of the Solar System | NASA/JPL-Caltech/SSI/Cornell | 2013 | orig.jpg | small.jpg | medium.jpg | 3600 | 2700
PIA12348 | Great Observatories Unique Views of the Milky Way | NASA/JPL-Caltech/ESA/CXC/STScI | 2009 | orig.jpg | small.jpg | medium.jpg | 9725 | 4862
PIA15413 | An Audience Favorite Nebula | NASA/JPL-Caltech/University of Wisconsin | 2012 | orig.jpg | small.jpg | medium.jpg | 3000 | 2400
PIA16613 | Dwarf Galaxy Spotted | NASA Goddard Space Flight Center/ESO/JPL-Caltech/DSS | 2013 | orig.jpg | small.jpg | medium.jpg | 5000 | 2812
PIA22568 | Cat's Paw Image 1 | NASA/JPL-Caltech | 2018 | orig.jpg | small.jpg | medium.jpg | 5000 | 1848
PIA14417 | Weighing in on the Dumbbell Nebula | NASA/JPL-Caltech/Harvard-Smithsonian CfA | 2011 | orig.jpg | small.jpg | medium.jpg | 2800 | 1400
"""

private const val IMAGES = "https://images-assets.nasa.gov/image"

/**
 * What NASA's library opens on, chosen by eye on 2026-12-25: a search there also finds diagrams, press photographs and
 * clean rooms. All are 2800 px or wider, and no file is
 * over 9 MB.
 */
internal val nasaCuratedPictures: List<Artwork> = curatedArtworks(PICTURES) { cells ->
    val id = cells.next()
    val title = cells.next()
    val credit = cells.next()
    val year = cells.next()
    val copies = "$IMAGES/$id/$id~"
    Artwork(
        source = ArtSource.Nasa,
        id = id,
        title = title,
        artist = credit,
        date = year,
        medium = "",
        dimensions = "",
        imageUrl = copies + cells.next(),
        thumbnailUrl = copies + cells.next(),
        objectUrl = "$NASA_DETAILS/$id",
        previewUrl = copies + cells.next(),
        width = cells.next().toInt(),
        height = cells.next().toInt(),
    )
}
