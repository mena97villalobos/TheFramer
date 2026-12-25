package com.mena97villalobos.theframer.gallery

import io.ktor.http.encodeURLPathPart

/** id | title | artist | date | medium | dimensions | object number | image | width | height */
private const val PAINTINGS = """
200107928 | The Night Watch Militia Company of District II under the Command of Captain Frans Banninck Cocq | Rembrandt van Rijn | 1642 | canvas, oil paint (paint) | height 379.5 cm x width 453.5 cm x weight 337 kg x weight 170 kg | SK-C-5 | PJEZO | 3840 | 3188
200108369 | The Milkmaid | Johannes Vermeer | c. 1660 | canvas, oil paint (paint) | height 45.5 cm x width 41 cm | SK-A-2344 | QkOGy | 3448 | 3840
200108371 | View of Houses in Delft, Known as ‘The Little Street’ | Johannes Vermeer | c. 1658 | canvas, oil paint (paint) | height 54.3 cm x width 44 cm x depth 9 cm | SK-A-2860 | wcmnK | 3136 | 3840
200108163 | Winter Landscape with Ice Skaters | Hendrick Avercamp | c. 1608 | panel, oil paint (paint) | support: height 77.3 cm x width 131.9 cm | SK-A-1718 | aXnzA | 3840 | 2226
200107959 | The Windmill at Wijk bij Duurstede | Jacob Isaacksz van Ruisdael | c. 1668 - c. 1670 | canvas, oil paint (paint) | height 83 cm x width 101 cm | SK-C-211 | XWEFp | 3840 | 3255
200108146 | The Threatened Swan | Jan Asselijn | c. 1650 | canvas, oil paint (paint) | height 144 cm x width 171 cm | SK-A-4 | hZepb | 3840 | 3195
200107934 | Isaac and Rebecca, Known as ‘The Jewish Bride’ | Rembrandt van Rijn | c. 1665 - c. 1669 | linen (material), oil paint (paint) | height 121.5 cm x width 166.5 cm | SK-C-216 | uRWXq | 3840 | 2793
200108012 | The Merry Family | Jan Havicksz. Steen | 1668 | canvas, oil paint (paint) | height 110.5 cm x width 141 cm | SK-C-229 | SbsFC | 3840 | 3019
200107874 | The Battle of Waterloo | Jan Willem Pieneman | 1824 | canvas, oil paint (paint) | height 567 cm x width 823 cm | SK-A-1115 | GebpD | 3840 | 2558
200109366 | Banquet at the Crossbowmen’s Guild in Celebration of the Treaty of Münster | Bartholomeus van der Helst | 1648 | canvas, oil paint (paint) | height 232 cm x width 547 cm | SK-C-2 | stWFo | 3840 | 1783
200107929 | The Sampling Officials of the Amsterdam Drapers’ Guild, Known as ‘The Syndics’ | Rembrandt van Rijn | 1662 | canvas, oil paint (paint) | height 191.5 cm x width 279 cm | SK-C-6 | cWWQE | 3840 | 2602
200109350 | Militia Company of District XI under the Command of Captain Reynier Reael | Pieter Codde, Frans Hals | 1637 | canvas, oil paint (paint) | frame: height 233 cm x width 452 cm | SK-C-374 | ZfDYa | 3840 | 1968
200109183 | Still Life with a Turkey Pie | Pieter Claesz | 1627 | panel, oil paint (paint) | support: height 76.5 cm x width 135 cm | SK-A-4646 | TmDqg | 3840 | 2130
200106038 | Landscape with a Stone Bridge | Rembrandt van Rijn | c. 1638 | panel, oil paint (paint) | height 29.5 cm x width 42.5 cm x depth 5.5 cm | SK-A-1935 | hodeb | 3840 | 2704
20013086 | View of the Golden Bend in the Herengracht | Gerrit Berckheyde | 1671 - 1672 | oil paint (paint), oak (wood) | height 42.5 cm x width 57.9 cm | SK-A-5003 | vYQLC | 3840 | 2802
200111714 | The Great Assembly of 1651 | Bartholomeus van Bassen | c. 1651 | panel, metal, oil paint (paint) | height 52 cm x width 66 cm | SK-C-1350 | TENcg | 3840 | 3007
200109454 | Morning Ride along the Beach | Anton Mauve | 1876 | canvas, oil paint (paint) | height 43.7 cm x width 68.6 cm | SK-A-3602 | eVjnU | 3840 | 2485
200108516 | Fishing for Souls | Adriaen Pietersz van de Venne | 1614 | panel, oil paint (paint) | frame: height 121.1 cm x width 211 cm | SK-A-447 | uaBGu | 3840 | 1995
200109305 | Farming Village at Twilight | Vincent van Gogh | 1884 | canvas, oil paint (paint) | height 57 cm x width 82 cm | SK-A-3307 | egrgo | 3840 | 2675
200108304 | Girl in a White Kimono | George Hendrik Breitner | 1894 | canvas, oil paint (paint) | height 59 cm x width 57 cm x depth 11 cm | SK-A-3584 | cQMKz | 3729 | 3840
"""

private const val IMAGES = "https://iiif.micr.io"
private const val PAGES = "https://www.rijksmuseum.nl/en/collection"

/**
 * Famous Rijksmuseum paintings, mostly landscape since the Frame is 16:9; The Milkmaid and The Little Street are
 * portrait, Girl in a White Kimono nearly square. They come with the app because the API needs one request a work.
 * Read from the live API on 2026-12-25: each record's rights are the Public Domain Mark 1.0, and the sizes are the
 * scans' own, fitted into the 3840 px asked for.
 */
internal object RijksmuseumCuratedArtworks {
    val artworks: List<Artwork> = curatedArtworks(PAINTINGS) { cells ->
        val id = cells.next()
        val title = cells.next()
        val artist = cells.next()
        val date = cells.next()
        val medium = cells.next()
        val dimensions = cells.next()
        val objectNumber = cells.next()
        val image = "$IMAGES/${cells.next()}/full"
        Artwork(
            source = ArtSource.Rijksmuseum,
            id = id,
            title = title,
            artist = artist,
            date = date,
            medium = medium,
            dimensions = dimensions,
            imageUrl = "$image/!$PANEL_LONG_SIDE,$PANEL_LONG_SIDE/0/default.jpg",
            thumbnailUrl = "$image/$THUMBNAIL_WIDTH,/0/default.jpg",
            objectUrl = "$PAGES/${objectNumber.encodeURLPathPart()}",
            previewUrl = "$image/$PREVIEW_WIDTH,/0/default.jpg",
            width = cells.next().toInt(),
            height = cells.next().toInt(),
        )
    }
}
