package com.mena97villalobos.theframer.gallery

import io.ktor.http.encodeURLPathPart

// Both lists: id | title | artist | date | medium | dimensions | object number | image and region | width | height

private const val PAINTINGS = """
200107928 | The Night Watch Militia Company of District II under the Command of Captain Frans Banninck Cocq | Rembrandt van Rijn | 1642 | canvas, oil paint (paint) | height 379.5 cm x width 453.5 cm x weight 337 kg x weight 170 kg | SK-C-5 | PJEZO/full | 3840 | 3188
200108369 | The Milkmaid | Johannes Vermeer | c. 1660 | canvas, oil paint (paint) | height 45.5 cm x width 41 cm | SK-A-2344 | QkOGy/full | 3448 | 3840
200108371 | View of Houses in Delft, Known as ‘The Little Street’ | Johannes Vermeer | c. 1658 | canvas, oil paint (paint) | height 54.3 cm x width 44 cm x depth 9 cm | SK-A-2860 | wcmnK/full | 3136 | 3840
200108163 | Winter Landscape with Ice Skaters | Hendrick Avercamp | c. 1608 | panel, oil paint (paint) | support: height 77.3 cm x width 131.9 cm | SK-A-1718 | aXnzA/pct:0.8,0.9,98.3,98.2 | 3840 | 2224
200107959 | The Windmill at Wijk bij Duurstede | Jacob Isaacksz van Ruisdael | c. 1668 - c. 1670 | canvas, oil paint (paint) | height 83 cm x width 101 cm | SK-C-211 | XWEFp/full | 3840 | 3255
200108146 | The Threatened Swan | Jan Asselijn | c. 1650 | canvas, oil paint (paint) | height 144 cm x width 171 cm | SK-A-4 | hZepb/full | 3840 | 3195
200107934 | Isaac and Rebecca, Known as ‘The Jewish Bride’ | Rembrandt van Rijn | c. 1665 - c. 1669 | linen (material), oil paint (paint) | height 121.5 cm x width 166.5 cm | SK-C-216 | uRWXq/full | 3840 | 2793
200108012 | The Merry Family | Jan Havicksz. Steen | 1668 | canvas, oil paint (paint) | height 110.5 cm x width 141 cm | SK-C-229 | SbsFC/full | 3840 | 3019
200107874 | The Battle of Waterloo | Jan Willem Pieneman | 1824 | canvas, oil paint (paint) | height 567 cm x width 823 cm | SK-A-1115 | GebpD/full | 3840 | 2558
200109366 | Banquet at the Crossbowmen’s Guild in Celebration of the Treaty of Münster | Bartholomeus van der Helst | 1648 | canvas, oil paint (paint) | height 232 cm x width 547 cm | SK-C-2 | stWFo/pct:4.2,9.2,91.6,81.6 | 3840 | 1588
200107929 | The Sampling Officials of the Amsterdam Drapers’ Guild, Known as ‘The Syndics’ | Rembrandt van Rijn | 1662 | canvas, oil paint (paint) | height 191.5 cm x width 279 cm | SK-C-6 | cWWQE/full | 3840 | 2602
200109350 | Militia Company of District XI under the Command of Captain Reynier Reael | Pieter Codde, Frans Hals | 1637 | canvas, oil paint (paint) | frame: height 233 cm x width 452 cm | SK-C-374 | ZfDYa/pct:4,6.8,92.2,86.8 | 3840 | 1853
200109183 | Still Life with a Turkey Pie | Pieter Claesz | 1627 | panel, oil paint (paint) | support: height 76.5 cm x width 135 cm | SK-A-4646 | TmDqg/full | 3840 | 2130
200106038 | Landscape with a Stone Bridge | Rembrandt van Rijn | c. 1638 | panel, oil paint (paint) | height 29.5 cm x width 42.5 cm x depth 5.5 cm | SK-A-1935 | hodeb/full | 3840 | 2704
20013086 | View of the Golden Bend in the Herengracht | Gerrit Berckheyde | 1671 - 1672 | oil paint (paint), oak (wood) | height 42.5 cm x width 57.9 cm | SK-A-5003 | vYQLC/full | 3840 | 2802
200111714 | The Great Assembly of 1651 | Bartholomeus van Bassen | c. 1651 | panel, metal, oil paint (paint) | height 52 cm x width 66 cm | SK-C-1350 | TENcg/full | 3840 | 3007
200109454 | Morning Ride along the Beach | Anton Mauve | 1876 | canvas, oil paint (paint) | height 43.7 cm x width 68.6 cm | SK-A-3602 | eVjnU/pct:1.1,1.3,97.8,97.4 | 3840 | 2475
200108516 | Fishing for Souls | Adriaen Pietersz van de Venne | 1614 | panel, oil paint (paint) | frame: height 121.1 cm x width 211 cm | SK-A-447 | uaBGu/full | 3840 | 1995
200109305 | Farming Village at Twilight | Vincent van Gogh | 1884 | canvas, oil paint (paint) | height 57 cm x width 82 cm | SK-A-3307 | egrgo/full | 3840 | 2675
200108304 | Girl in a White Kimono | George Hendrik Breitner | 1894 | canvas, oil paint (paint) | height 59 cm x width 57 cm x depth 11 cm | SK-A-3584 | cQMKz/full | 3729 | 3840
"""

private const val PRINTS = """
200134564 | Under the Wave off Kanagawa | Katsushika Hokusai | 1829 - 1833 | color woodcut, nishiki-e | height 254 mm x width 375 mm | RP-P-1956-733 | MFiyA/pct:2.1,2.3,96.1,95.6 | 3840 | 2608
200134811 | Kanbara: Evening Snow | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 231 mm x width 356 mm | RP-P-1960-378 | Vdkkm/pct:8.2,10.5,82.4,79.8 | 3840 | 2594
200134562 | Clear Weather with a Southerly Wind | Katsushika Hokusai | 1829 - 1833 | color woodcut, nishiki-e | height 261 mm x width 376 mm | RP-P-1952-183 | hnCqM/pct:5.5,7.6,89.3,85.5 | 3840 | 2678
200134809 | Mishima: Morning Mist | Utagawa Hiroshige | 1828 - 1835 | color woodcut | height 232 mm x width 366 mm | RP-P-1960-376 | qbcTK/pct:5.5,2.7,89.4,92.5 | 3840 | 2500
200134563 | Rainstorm at the Foot of the Mountain | Katsushika Hokusai | 1829 - 1833 | color woodcut | height 254 mm x width 375 mm | RP-P-1956-728 | NPmMY/pct:3.5,4.1,93.2,91.3 | 3840 | 2614
200134810 | Numazu: Twilight | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 233 mm x width 366 mm | RP-P-1960-375 | EwzgW/pct:8.2,11.7,82.7,78.7 | 3840 | 2468
200134565 | The Beach of Shichirigahama in Sagami Province | Katsushika Hokusai | 1830 - 1834 | color woodcut, aizuri-e | height 254 mm x width 369 mm | RP-P-1956-731 | KVhAR/pct:6.3,8.6,87.2,81.8 | 3840 | 2563
200134808 | Hakone: View of the Lake | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 246 mm x width 358 mm | RP-P-1963-5 | Xeeoe/pct:5.9,10.5,85.5,78.8 | 3840 | 2650
200134566 | Mishima Pass in Kai Province | Katsushika Hokusai | 1829 - 1833 | color woodcut, nishiki-e | height 368 mm x width 254 mm | RP-P-1956-734 | uOqKv/pct:7.3,9.3,85.2,82.4 | 3840 | 2639
200134806 | Kanagawa: Uphill | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 243 mm x width 359 mm | AK-MAK-924 | Mojax/pct:1.3,7.5,97.2,85.1 | 3840 | 2438
200134567 | Lake Suwa in Shinano Province | Katsushika Hokusai | 1829 - 1833 | color woodcut, aizuri-e | height 254 mm x width 367 mm | RP-P-1956-730 | dxatQ/pct:5.7,8.1,88.3,83.8 | 3840 | 2644
200134812 | Shirasuka: Downhill | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 250 mm x width 379 mm | RP-P-1980-7 | ThLLk/pct:7.4,10.5,86,83.2 | 3840 | 2484
200134569 | Watching the Sunset at Ryogoku Bridge from the Onmaya Embankment | Katsushika Hokusai | 1831 - 1835 | color woodcut, nishiki-e | height 258 mm x width 376 mm | RP-P-1956-727 | YIRmd/pct:6.5,6.9,87.2,84.4 | 3840 | 2633
200134813 | Yoshida: The Bridge over the Toyo River | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 244 mm x width 363 mm | RP-P-OB-JAP-10 | ZZaHH/pct:9.1,11.3,84.6,78.4 | 3840 | 2503
200134570 | Nakahara in Sagami Province | Katsushika Hokusai | 1831 - 1835 | color woodcut, nishiki-e | height 256 mm x width 382 mm | RP-P-1969-4 | jaaDS/pct:1.5,2,97.3,95.8 | 3840 | 2556
200134814 | Miya: Shinto Ceremony at the Atsuta Shrine | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 225 mm x width 346 mm | RP-P-OB-JAP-11 | auuIF/pct:5.3,8.3,88.4,86.3 | 3840 | 2479
200134571 | Fuji from the Katakura Tea Fields in Suruga Province | Katsushika Hokusai | 1831 - 1835 | color woodcut, nishiki-e | height 254 mm x width 374 mm | RP-P-1971-43 | eKhCQ/pct:1.7,2.7,96.1,94.9 | 3840 | 2617
200134815 | Downpour at Shono | Utagawa Hiroshige | 1828 - 1838 | color woodcut, nishiki-e | height 251 mm x width 367 mm | RP-P-1956-740 | ASyyl/pct:7.9,14.2,82,76.2 | 3840 | 2475
200134816 | Kameyama: Clear Weather after Snow | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 242 mm x width 366 mm | RP-P-1960-377 | DKpwW/pct:9,12.9,80.6,77.1 | 3840 | 2503
200134817 | Minakuchi: Kanpyo, the Famous Local Product | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 224 mm x width 349 mm | RP-P-1952-181 | bfPQk/pct:3.5,8,93,87.6 | 3840 | 2489
200134805 | The Cliff at Kokufu in Shimosa Province | Utagawa Hiroshige | 1825 - 1835 | color woodcut | height 227 mm x width 339 mm | RP-P-1971-41 | gKFrz/pct:1.7,1.8,96.6,97.2 | 3840 | 2561
200134801 | Cherry Trees in Leaf along the Sumida River | Utagawa Hiroshige | 1828 - 1833 | color woodcut, nishiki-e | height 250 mm x width 377 mm | RP-P-1956-735 | KeUoM/pct:8,15,84.5,79.3 | 3840 | 2531
200134818 | Kyoto: The Great Bridge at Sanjo | Utagawa Hiroshige | 1828 - 1835 | color woodcut, nishiki-e | height 222 mm x width 348 mm | RP-P-1960-280 | BYbja/pct:3.4,8.6,92.8,88.9 | 3840 | 2498
200134819 | Geese Alighting at Katata | Utagawa Hiroshige | 1833 - 1837 | color woodcut, nishiki-e | height 255 mm x width 382 mm | RP-P-1956-736 | dsGHT/pct:6.5,9.2,88.5,85.8 | 3840 | 2492
200134820 | Autumn Moon at Ishiyama | Utagawa Hiroshige | 1833 - 1837 | color woodcut, nishiki-e | height 245 mm x width 370 mm | RP-P-1956-737 | XuKvO/pct:4.1,6.6,91.7,86.3 | 3840 | 2464
200134821 | Evening Glow at Seta | Utagawa Hiroshige | 1833 - 1837 | color woodcut, nishiki-e | height 225 mm x width 349 mm | RP-P-1960-278 | hjffT/pct:1.7,1.5,96.5,96.2 | 3840 | 2475
200134823 | The Yodo River | Utagawa Hiroshige | 1833 - 1837 | color woodcut, nishiki-e | height 256 mm x width 378 mm | RP-P-1956-747 | PeNpi/pct:7.1,9.2,87,80.9 | 3840 | 2395
200134824 | Arashiyama in Full Bloom | Utagawa Hiroshige | 1833 - 1837 | nishiki-e | height 232 mm x width 371 mm | RP-P-1956-746 | kTiwE/pct:5.4,7.5,89.7,87.7 | 3840 | 2420
200134825 | The Gion Shrine in the Snow | Utagawa Hiroshige | 1833 - 1837 | color woodcut, nishiki-e | height 249 mm x width 374 mm | RP-P-1956-738 | cBquG/pct:3.6,8,90.6,85.1 | 3840 | 2395
"""

private const val IMAGES = "https://iiif.micr.io"
private const val PAGES = "https://www.rijksmuseum.nl/en/collection"

/**
 * The works the Rijksmuseum opens on. They come with the app because its API needs one request a work. Read from the
 * live API on 2026-12-25: each record's rights are the Public Domain Mark 1.0, and the sizes are the scans' own, fitted
 * into the 3840 px asked for.
 */
internal object RijksmuseumCuratedArtworks {
    /**
     * Famous paintings, mostly landscape since the Frame is 16:9; The Milkmaid and The Little Street are portrait, Girl
     * in a White Kimono nearly square. Four scans show the frame or the bare edge of the painting, so those are asked
     * for without it.
     */
    val paintings: List<Artwork> = curatedArtworks(PAINTINGS) { work(ArtSource.Rijksmuseum, it) }

    /**
     * Landscapes by Hokusai and Hiroshige, in turn. The scans show the whole sheet, so each picture is asked for
     * without its paper margins, which would stand at the sides of the TV. The museum gives all but two of the titles
     * in Dutch only: the English here is a translation.
     */
    val prints: List<Artwork> = curatedArtworks(PRINTS) { work(ArtSource.RijksmuseumPrints, it) }

    private fun work(source: ArtSource, cells: Iterator<String>): Artwork {
        val id = cells.next()
        val title = cells.next()
        val artist = cells.next()
        val date = cells.next()
        val medium = cells.next()
        val dimensions = cells.next()
        val objectNumber = cells.next()
        val image = "$IMAGES/${cells.next()}"
        return Artwork(
            source = source,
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
