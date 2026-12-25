package com.mena97villalobos.theframer.gallery

/** id | title | artist | date | medium | dimensions | image folder | image file | width | height */
private const val PAINTINGS = """
436535 | Wheat Field with Cypresses | Vincent van Gogh | 1889 | Oil on canvas | 28 13/16 × 36 3/4 in. (73.2 × 93.4 cm) | ep | DP-42549-001.jpg | 4000 | 3184
437998 | Olive Trees | Vincent van Gogh | 1889 | Oil on canvas | 28 5/8 x 36 1/4 in. (72.7 x 92.1 cm) | ep | DT1946.jpg | 3811 | 3040
436528 | Irises | Vincent van Gogh | 1890 | Oil on canvas | 29 x 36 1/4 in. (73.7 x 92.1 cm) | ep | DP346474.jpg | 4000 | 3172
436524 | Sunflowers | Vincent van Gogh | 1887 | Oil on canvas | 17 x 24 in. (43.2 x 61 cm) | ep | DP-41223-001.jpg | 4000 | 2826
45434 | Under the Wave off Kanagawa (Kanagawa oki nami ura), also known as The Great Wave, from the series Thirty-six Views of Mount Fuji (Fugaku sanjūrokkei) | Katsushika Hokusai | ca. 1830–32 | Woodblock print; ink and color on paper | 10 1/8 x 14 15/16 in. (25.7 x 37.9 cm) | as | DP130155.jpg | 3859 | 2594
435809 | The Harvesters | Pieter Bruegel the Elder | 1565 | Oil on oak | Overall, including added strips at top, bottom, and right, 46 7/8 x 63 3/4 in. (119 x 162 cm); original painted surface 45 7/8 x 62 7/8 in. (116.5 x 159.5 cm) | ep | DP119115.jpg | 3811 | 2809
437654 | Circus Sideshow (Parade de cirque) | Georges Seurat | 1887–88 | Oil on canvas | 39 1/4 x 59 in. (99.7 x 149.9 cm) | ep | DP375450_cropped.jpg | 3920 | 2621
435878 | Mont Sainte-Victoire | Paul Cézanne | ca. 1902–6 | Oil on canvas | 22 1/2 x 38 1/4 in. (57.2 x 97.2 cm) | ep | 77J_045R2M.jpg | 3001 | 1780
435872 | The Gulf of Marseille Seen from L'Estaque | Paul Cézanne | ca. 1885 | Oil on canvas | 28 3/4 x 39 1/2 in. (73 x 100.3 cm) | ep | DT1029.jpg | 1905 | 1392
435868 | The Card Players | Paul Cézanne | 1890–92 | Oil on canvas | 25 3/4 x 32 1/4 in. (65.4 x 81.9 cm) | ep | DP231550.jpg | 3909 | 3112
10497 | View from Mount Holyoke, Northampton, Massachusetts, after a Thunderstorm—The Oxbow | Thomas Cole | 1836 | Oil on canvas | 51 1/2 x 76 in. (130.8 x 193 cm) | ad | DP-12550-001.jpg | 4000 | 2733
10501 | View on the Catskill—Early Autumn | Thomas Cole | 1836–37 | Oil on canvas | 39 x 63 in. (99.1 x 160cm) | ad | DT2639.jpg | 3811 | 2379
10154 | The Rocky Mountains, Lander's Peak | Albert Bierstadt | 1863 | Oil on canvas | 73 1/2 x 120 3/4 in. (186.7 x 306.7 cm) | ad | DT82.jpg | 3811 | 2284
10149 | Canadian Rockies (Lake Louise) | Albert Bierstadt | ca. 1889 | Oil on paper mounted to board | 14 3/4 x 21in. (37.5 x 53.3cm) | ad | DT7282.jpg | 3811 | 2633
10481 | Heart of the Andes | Frederic Edwin Church | 1859 | Oil on canvas | 66 1/8 x 120 3/16 in. (168 x 302.9cm) | ad | DT78.jpg | 3811 | 2099
435922 | Salisbury Cathedral from the Bishop's Grounds | John Constable | ca. 1825 | Oil on canvas | 34 5/8 x 44 in. (87.9 x 111.8 cm) | ep | DP164837.jpg | 1955 | 1541
437853 | Venice, from the Porch of Madonna della Salute | Joseph Mallord William Turner | ca. 1835 | Oil on canvas | 36 x 48 1/8 in. (91.4 x 122.2 cm) | ep | DP169568.jpg | 1959 | 1461
437854 | Whalers | Joseph Mallord William Turner | ca. 1845 | Oil on canvas | 36 1/8 x 48 1/4 in. (91.8 x 122.6 cm) | ep | DP-13360-001.jpg | 3958 | 2967
438102 | The Grand Canal, Venice, Looking Southeast, with the Campo della Carità to the Right | Canaletto (Giovanni Antonio Canal) | 1730s | Oil on canvas | 18 1/2 × 30 5/8 in. (47 × 77.8 cm) | ep | Wrightsman18.jpg | 3404 | 2098
435839 | Piazza San Marco | Canaletto (Giovanni Antonio Canal) | late 1720s | Oil on canvas | 27 x 44 1/4 in. (68.6 x 112.4 cm) | ep | DP-14286-009.jpg | 3971 | 2448
438117 | The Island of San Michele, Venice | Francesco Guardi | 1770s | Oil on canvas | 19 × 30 3/4 in. (48.3 × 78.1 cm) | ep | Wrightsman23.jpg | 3437 | 2188
11122 | The Gulf Stream | Winslow Homer | 1899; reworked by 1906 | Oil on canvas | 28 1/8 x 49 1/8 in. (71.4 x 124.8 cm) | ad | DP-20821-001.jpg | 4000 | 2468
436947 | Boating | Edouard Manet | 1874 | Oil on canvas | 38 1/4 x 51 1/4 in. (97.2 x 130.2 cm) | ep | DP-25466-001.jpg | 4000 | 3052
436965 | The Monet Family in Their Garden at Argenteuil | Edouard Manet | 1874 | Oil on canvas | 24 x 39 1/4 in. (61 x 99.7 cm) | ep | DP-25465-001.jpg | 4000 | 2518
437683 | Sahurs Meadows in Morning Sun | Alfred Sisley | 1894 | Oil on canvas | 28 3/4 x 36 1/4 in. (73 x 92.1 cm) | ep | DP-20336-001.jpg | 4000 | 3185
437312 | The Garden of the Tuileries on a Winter Afternoon | Camille Pissarro | 1899 | Oil on canvas | 28 7/8 x 36 3/8 in. (73.3 x 92.4 cm) | ep | DP-14936-037.jpg | 4000 | 3184
437310 | The Boulevard Montmartre on a Winter Morning | Camille Pissarro | 1897 | Oil on canvas | 25 1/2 x 32 in. (64.8 x 81.3 cm) | ep | DP-21959-001.jpg | 4000 | 3230
435988 | Ville-d'Avray | Camille Corot | 1870 | Oil on canvas | 21 5/8 x 31 1/2 in. (54.9 x 80 cm) | ep | DP-19283-001.jpg | 4000 | 2742
436006 | Marine: The Waterspout | Gustave Courbet | 1870 | Oil on canvas | 27 1/8 x 39 1/4 in. (68.9 x 99.7 cm) | ep | DT1965.jpg | 3811 | 2641
438000 | Three Tahitian Women | Paul Gauguin | 1896 | Oil on wood | 9 5/8 x 17 in. (24.4 x 43.2 cm) | ep | DT1954.jpg | 3811 | 2198
13223 | Cremorne Gardens, No. 2 | James McNeill Whistler | ca. 1870–80 | Oil on canvas | 27 x 53 1/8 in. (68.6 x 134.9 cm) | ad | DT2780.jpg | 3811 | 1950
437534 | The Triumph of Henry IV | Peter Paul Rubens | ca. 1630 | Oil on wood | 19 1/2 x 32 7/8 in. (49.5 x 83.5 cm) | ep | DT5154.jpg | 3811 | 2248
435702 | The Horse Fair | Rosa Bonheur | 1852–55 | Oil on canvas | 96 1/4 x 199 1/2 in. (244.5 x 506.7 cm) | ep | DP-23550-001.jpg | 4000 | 2043
11417 | Washington Crossing the Delaware | Emanuel Leutze | 1851 | Oil on canvas | 149 x 255 in. (378.5 x 647.7 cm) | ad | DP215410.jpg | 1937 | 1135
437329 | The Abduction of the Sabine Women | Nicolas Poussin | probably 1633–34 | Oil on canvas | 60 7/8 x 82 5/8 in. (154.6 x 209.9 cm) | ep | DP-29324-001.jpg | 4000 | 2973
436105 | The Death of Socrates | Jacques Louis David | 1787 | Oil on canvas | 51 x 77 1/4 in. (129.5 x 196.2 cm) | ep | DP-13139-001.jpg | 4000 | 2663
438417 | Two Men Contemplating the Moon | Caspar David Friedrich | ca. 1825–30 | Oil on canvas | 13 3/4 x 17 1/4 in. (34.9 x 43.8 cm) | ep | DP-31997-001-NEW.jpg | 4000 | 3237
435844 | The Musicians | Caravaggio (Michelangelo Merisi) | 1597 | Oil on canvas | 36 1/4 x 46 5/8 in. (92.1 x 118.4 cm) | ep | DP-687-001.jpg | 4000 | 3105
436575 | View of Toledo | El Greco (Domenikos Theotokopoulos) | ca. 1599–1600 | Oil on canvas | 47 3/4 x 42 3/4 in. (121.3 x 108.6 cm) | ep | DP349564.jpg | 3496 | 3934
437881 | Young Woman with a Water Pitcher | Johannes Vermeer | ca. 1662 | Oil on canvas | 18 x 16 in. (45.7 x 40.6 cm) | ep | DP353257.jpg | 3437 | 3866
437394 | Aristotle with a Bust of Homer | Rembrandt (Rembrandt van Rijn) | 1653 | Oil on canvas | 56 1/2 x 53 3/4 in. (143.5 x 136.5 cm) | ep | DP-30758-001.jpg | 3792 | 4000
438817 | The Dance Class | Edgar Degas | 1874 | Oil on canvas | 32 7/8 x 30 3/8 in. (83.5 x 77.2 cm) | ep | DP-20101-001.jpg | 3710 | 4000
"""

private const val IMAGES = "https://images.metmuseum.org/CRDImages"
private const val PAGES = "https://www.metmuseum.org/art/collection/search"

/**
 * Famous paintings at The Met (and Hokusai's Great Wave), mostly landscape since the Frame is 16:9. They come with the
 * app because the API needs one request a work and refuses quick bursts. Read from the live API on 2026-12-25: each
 * record is public domain, both copies of each picture answered, and the sizes are the original files' own.
 */
internal object MetCuratedArtworks {
    val artworks: List<Artwork> = curatedArtworks(PAINTINGS) { cells ->
        val id = cells.next()
        val title = cells.next()
        val artist = cells.next()
        val date = cells.next()
        val medium = cells.next()
        val dimensions = cells.next()
        val folder = cells.next()
        val file = cells.next()
        Artwork(
            source = ArtSource.Met,
            id = id,
            title = title,
            artist = artist,
            date = date,
            medium = medium,
            dimensions = dimensions,
            imageUrl = "$IMAGES/$folder/original/$file",
            thumbnailUrl = "$IMAGES/$folder/web-large/$file",
            objectUrl = "$PAGES/$id",
            width = cells.next().toInt(),
            height = cells.next().toInt(),
        )
    }
}
