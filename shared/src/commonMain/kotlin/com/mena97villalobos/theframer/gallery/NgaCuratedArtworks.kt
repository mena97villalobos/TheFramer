package com.mena97villalobos.theframer.gallery

/** id | title | artist | date | medium | dimensions | page | image | width | height */
private const val PAINTINGS = """
74796 | The Japanese Footbridge | Claude Monet | 1899 | Oil on canvas | 81.3 x 101.6 cm (32 x 40 in.) | japanese-footbridge | 0b9cefb5-1ee4-401a-8154-8d4039191a28 | 3840 | 3096
163323 | Green Wheat Fields, Auvers | Vincent van Gogh | 1890 | Oil on canvas | 72.39 × 91.44 cm (28 1/2 × 36 in.) | green-wheat-fields-auvers | b479275a-4f8a-4702-83c2-9dcc4cbe60ce | 3840 | 3014
1225 | Keelmen Heaving in Coals by Moonlight | Joseph Mallord William Turner | 1835 | Oil on canvas | 92.3 x 122.8 cm (36 5/16 x 48 3/8 in.) | keelmen-heaving-coals-moonlight | c1e33e8d-ffe4-4d20-a267-87ffcf94f7ce | 3840 | 2852
52450 | The Voyage of Life: Childhood | Thomas Cole | 1842 | Oil on canvas | 134.3 x 195.3 cm (52 7/8 x 76 7/8 in.) | voyage-life-childhood | 5b94c264-aaea-4f4b-bbdc-5c04bfd353b4 | 3840 | 2594
71503 | Lake Lucerne | Albert Bierstadt | 1858 | Oil on canvas | 182.9 x 304.8 cm (72 x 120 in.) | lake-lucerne | 5f1692b3-d8ed-4a65-a4f5-281387550c8d | 3840 | 2293
166436 | Niagara | Frederic Edwin Church | 1857 | Oil on canvas | 101.6 × 229.9 cm (40 × 90 1/2 in.) | niagara | 4d6a4fa1-db74-4586-a753-9951bc5945a3 | 3840 | 1782
32588 | The Square of Saint Mark's, Venice | Canaletto | 1742/1744 | Oil on canvas | 114.6 x 153 cm (45 1/8 x 60 1/4 in.) | square-saint-marks-venice | c25be5bf-4592-4102-a908-17082b19542d | 3840 | 2842
1147 | Wivenhoe Park, Essex | John Constable | 1816 | Oil on canvas | 56.1 x 101.2 cm (22 1/16 x 39 13/16 in.) | wivenhoe-park-essex | c49fa4a0-1e3a-4038-b7dd-ad9036146e73 | 3840 | 2080
45866 | Château Noir | Paul Cezanne | 1900/1904 | Oil on canvas | 73.7 x 96.6 cm (29 x 38 1/16 in.) | chateau-noir | 957d7147-9e54-473f-bd03-79b84d327c59 | 3840 | 2934
39759 | Oarsmen at Chatou | Auguste Renoir | 1879 | Oil on canvas | 81.2 × 100.2 cm (31 15/16 × 39 7/16 in.) | oarsmen-chatou | 1153f2b7-bfe6-4159-8ca4-211ce86564b1 | 3840 | 3124
30228 | Breezing Up (A Fair Wind) | Winslow Homer | 1873-1876 | Oil on canvas | 61.5 x 97 cm (24 3/16 x 38 3/16 in.) | breezing-fair-wind | 406b5d56-d196-4bb0-b2e0-5a2f6fd52d0a | 3840 | 2417
46523 | The Houses of Parliament, Sunset | Claude Monet | 1903 | Oil on canvas | 81.3 x 92.5 cm (32 x 36 7/16 in.) | houses-parliament-sunset | 9eae6258-ec1c-442f-b353-a89cff510113 | 3840 | 3392
61374 | The Bridge at Argenteuil | Claude Monet | 1874 | Oil on canvas | 60 x 79.7 cm (23 5/8 x 31 3/8 in.) | bridge-argenteuil | 7372b15a-3830-43bf-8c41-4836619312b7 | 3840 | 2879
46627 | The Olive Orchard | Vincent van Gogh | 1889 | Oil on canvas | 73 × 92 cm (28 3/4 × 36 1/4 in.) | olive-orchard | f07617e8-43ad-4954-8223-4b40dce37061 | 3840 | 3030
1224 | Venice: The Dogana and San Giorgio Maggiore | Joseph Mallord William Turner | 1834 | Oil on canvas | 91.5 × 122 cm (36 × 48 1/16 in.) | venice-dogana-and-san-giorgio-maggiore | e69c25bb-f772-4ac2-966f-2954eb420a84 | 3840 | 2845
52451 | The Voyage of Life: Youth | Thomas Cole | 1842 | Oil on canvas | 134.3 x 194.9 cm (52 7/8 x 76 3/4 in.) | voyage-life-youth | 1c3a0c23-3926-4475-b9b8-59cb1d72b410 | 3840 | 2627
124525 | The Last of the Buffalo | Albert Bierstadt | 1888-1889 | Oil on canvas | 180.3 × 301.63 cm (71 × 118 3/4 in.) | last-buffalo | d5d978ed-61c4-4c14-8c5d-1c2444d76301 | 3840 | 2264
50299 | El Rio de Luz (The River of Light) | Frederic Edwin Church | 1877 | Oil on canvas | 138.1 x 213.7 cm (54 3/8 x 84 1/8 in.) | el-rio-de-luz-river-light | 9d96691b-10b2-44c9-8670-a642e0cd9ce2 | 3840 | 2482
53122 | Montagne Sainte-Victoire, from near Gardanne | Paul Cezanne | c. 1887 | Oil on canvas | 67.2 x 91.3 cm (26 7/16 x 35 15/16 in.) | montagne-sainte-victoire-near-gardanne | ab3bbe10-cfa7-479b-86df-d13a476e975c | 3840 | 2800
46471 | Watson and the Shark | John Singleton Copley | 1778 | Oil on canvas | 182.1 x 229.7 cm (71 11/16 x 90 7/16 in.) | watson-and-shark | b38ce693-ba56-4953-9c2c-d8139fe4b059 | 3840 | 3045
46569 | The Boating Party | Mary Cassatt | 1893/1894 | Oil on canvas | 90 x 117.3 cm (35 7/16 x 46 3/16 in.) | boating-party | f8b6727d-6998-4f2a-9708-8694b9c69f54 | 3840 | 2940
43624 | The Railway | Edouard Manet | 1873 | Oil on canvas | 93.3 x 111.5 cm (36 3/4 x 43 7/8 in.) | railway | 57b84473-f6f3-4bab-ad88-344bb4d56fb7 | 3840 | 3117
46624 | Fatata te Miti (By the Sea) | Paul Gauguin | 1892 | Oil on canvas | 67.9 x 91.5 cm (26 3/4 x 36 in.) | fatata-te-miti-sea | 4f9268d4-c250-4dd8-9bee-d08d8942b8d1 | 3840 | 2841
66404 | Skiffs | Gustave Caillebotte | 1877 | Oil on canvas | 88.9 x 116.2 cm (35 x 45 3/4 in.) | skiffs | 3313430c-1c8b-4b56-9563-7b20a070c6ef | 3840 | 2930
61383 | The Lighthouse at Honfleur | Georges Seurat | 1886 | Oil on canvas | 66.7 × 81.9 cm (26 1/4 × 32 1/4 in.) | lighthouse-honfleur | 68979753-2414-4f87-9111-8f7566d54077 | 3840 | 3125
66436 | Flood at Port-Marly | Alfred Sisley | 1872 | Oil on canvas | 46.4 x 61 cm (18 1/4 x 24 in.) | flood-port-marly | b74f7de3-fb66-406b-80b9-3a8381097bf6 | 3840 | 2856
576 | The Maas at Dordrecht | Aelbert Cuyp | c. 1650 | Oil on canvas | 114.9 x 170.2 cm (45 1/4 x 67 in.) | maas-dordrecht | 317eb85d-cb70-4408-837b-bcaff6de5f85 | 3840 | 2590
80924 | The Fortress of Königstein | Bernardo Bellotto | 1756-1758 | Oil on canvas | 133 x 235.7 cm (52 3/8 x 92 13/16 in.) | fortress-konigstein | 8b3b5c3e-0b36-4229-bbcf-645cd16126f9 | 3840 | 2135
50721 | A Scene on the Ice | Hendrick Avercamp | c. 1625 | Oil on panel | 39.2 x 77 cm (15 7/16 x 30 5/16 in.) | scene-ice | af3e7276-2f9f-47ab-92dd-4a79b4aa9178 | 3840 | 1949
51095 | The Judgment of Paris | Claude Lorrain | 1645/1646 | Oil on canvas | 112.3 x 149.5 cm (44 3/16 x 58 7/8 in.) | judgment-paris | 6f7521dc-a2a8-4c9f-8206-f3db66eccb86 | 3840 | 2879
30776 | The Lackawanna Valley | George Inness | c. 1856 | Oil on canvas | 86 x 127.5 cm (33 7/8 x 50 3/16 in.) | lackawanna-valley | 41934d82-bfb0-447b-b36e-d06dca991243 | 3840 | 2576
57611 | Lumber Schooners at Evening on Penobscot Bay | Fitz Henry Lane | 1863 | Oil on canvas | 62.5 x 96.8 cm (24 5/8 x 38 1/8 in.) | lumber-schooners-evening-penobscot-bay | bb495b04-4887-4089-973c-c8ee58f8aad4 | 3840 | 2457
50281 | Rio de Janeiro Bay | Martin Johnson Heade | 1864 | Oil on canvas | 45.5 x 91.1 cm (17 15/16 x 35 7/8 in.) | rio-de-janeiro-bay | 8175e345-711c-463c-9192-9814abaac5b6 | 3840 | 1896
46586 | A View near Volterra | Jean-Baptiste-Camille Corot | 1838 | Oil on canvas | 69.9 x 95.5 cm (27 1/2 x 37 5/8 in.) | view-near-volterra | b2e0595c-22b9-4b4c-a533-57a15a7ae6d0 | 3840 | 2799
52192 | The Harbor at Lorient | Berthe Morisot | 1869 | Oil on canvas | 43.5 x 73 cm (17 1/8 x 28 3/4 in.) | harbor-lorient | bf6c7c73-82e8-4ef7-8ac8-71920c8eb2b9 | 3840 | 2276
130555 | Northern Landscape, Spring | Caspar David Friedrich | c. 1825 | Oil on canvas | 35.3 × 49.1 cm (13 7/8 × 19 5/16 in.) | northern-landscape-spring | 40bb6453-0326-4377-8ffd-872226a0e5d8 | 3840 | 2764
52178 | Farmhouse in Provence | Vincent van Gogh | 1888 | Oil on canvas | 46.1 x 60.9 cm (18 1/8 x 24 in.) | farmhouse-provence | 51c369a2-cc20-43f6-8262-25877c4377eb | 3840 | 2880
52279 | Rotterdam Ferry-Boat | Joseph Mallord William Turner | 1833 | Oil on canvas | 92.3 x 122.5 cm (36 5/16 x 48 1/4 in.) | rotterdam-ferry-boat | d902b68e-b9cc-448c-856c-9bf49745d31d | 3840 | 2869
46658 | Waterloo Bridge, Gray Day | Claude Monet | 1903 | Oil on canvas | 65.1 x 100 cm (25 5/8 x 39 3/8 in.) | waterloo-bridge-gray-day | 5f0f2f71-1428-4fc7-a951-0fab4fe39ffd | 3840 | 2476
39763 | Right and Left | Winslow Homer | 1909 | Oil on canvas | 71.8 x 122.9 cm (28 1/4 x 48 3/8 in.) | right-and-left | 9ef2a890-2516-4f5a-bcc7-cc70a22125b5 | 3840 | 2222
1236 | Woman Holding a Balance | Johannes Vermeer | c. 1664 | Oil on canvas | 39.7 x 35.5 cm (15 5/8 x 14 in.) | woman-holding-balance | c948cf32-e6c7-41a0-a053-0ad0562960c4 | 3394 | 3840
61379 | Woman with a Parasol - Madame Monet and Her Son | Claude Monet | 1875 | Oil on canvas | 100 x 81 cm (39 3/8 x 31 7/8 in.) | woman-parasol-madame-monet-and-her-son | 99758d9d-c10b-4d02-a198-7e49afb1f3a6 | 3098 | 3840
"""

private const val IMAGES = "https://api.nga.gov/iiif"
private const val PAGES = "https://www.nga.gov/artworks"

/**
 * Famous paintings at the National Gallery of Art, Washington. The NGA has no search API, so this list was built from
 * its open data (github.com/NationalGalleryOfArt/opendata: objects.csv and published_images.csv), keeping paintings
 * whose primary image is open access, mostly landscape since the Frame is 16:9. Checked live on 2026-12-19: every
 * IIIF image rendered at 3840 px on the long side, and every object page answered 200.
 */
object NgaCuratedArtworks {
    val artworks: List<Artwork> = curatedArtworks(PAINTINGS) { cells ->
        val id = cells.next()
        val title = cells.next()
        val artist = cells.next()
        val date = cells.next()
        val medium = cells.next()
        val dimensions = cells.next()
        // The site answers 404 for the id without the title after it.
        val page = "$PAGES/$id-${cells.next()}"
        val image = "$IMAGES/${cells.next()}/full"
        Artwork(
            source = ArtSource.Nga,
            id = id,
            title = title,
            artist = artist,
            date = date,
            medium = medium,
            dimensions = dimensions,
            imageUrl = "$image/!$PANEL_LONG_SIDE,$PANEL_LONG_SIDE/0/default.jpg",
            thumbnailUrl = "$image/$THUMBNAIL_WIDTH,/0/default.jpg",
            objectUrl = page,
            previewUrl = "$image/$PREVIEW_WIDTH,/0/default.jpg",
            width = cells.next().toInt(),
            height = cells.next().toInt(),
        )
    }
}
