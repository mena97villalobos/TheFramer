package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lists that come with the app are generated, so a cell that moved would show here. */
class CuratedArtworksTest {
    private val lists = mapOf(
        ArtSource.Met to MetCuratedArtworks.artworks,
        ArtSource.Rijksmuseum to RijksmuseumCuratedArtworks.paintings,
        ArtSource.RijksmuseumPrints to RijksmuseumCuratedArtworks.prints,
        ArtSource.Nga to NgaCuratedArtworks.artworks,
        ArtSource.Nasa to nasaCuratedPictures,
    )

    @Test
    fun everyListIsCompleteAndNamesNoWorkTwice() {
        assertEquals(listOf(39, 20, 29, 42, 21), lists.values.map { it.size })
        lists.values.forEach { list -> assertEquals(list.size, list.map { it.key }.toSet().size) }
    }

    @Test
    fun everyWorkHasItsSourceItsWordsAndItsPictures() {
        lists.forEach { (source, list) ->
            list.forEach { work ->
                assertEquals(source, work.source, work.key)
                val facts = if (source == ArtSource.Nasa) emptyList() else listOf(work.medium, work.dimensions)
                assertTrue((facts + work.title + work.artist + work.date).all { it.isNotBlank() }, work.key)
                val links = listOf(work.imageUrl, work.thumbnailUrl, work.previewUrl, work.objectUrl)
                assertTrue(links.all { it.startsWith("https://") && ' ' !in it }, work.key)
                assertTrue(work.width > 1900 && work.height > 1000, work.key)
            }
        }
    }

    @Test
    fun oneOfEachReadsAsItsMuseumGivesIt() {
        assertEquals(
            Artwork(
                source = ArtSource.Met,
                id = "11417",
                title = "Washington Crossing the Delaware",
                artist = "Emanuel Leutze",
                date = "1851",
                medium = "Oil on canvas",
                dimensions = "149 x 255 in. (378.5 x 647.7 cm)",
                imageUrl = "https://images.metmuseum.org/CRDImages/ad/original/DP215410.jpg",
                thumbnailUrl = "https://images.metmuseum.org/CRDImages/ad/web-large/DP215410.jpg",
                objectUrl = "https://www.metmuseum.org/art/collection/search/11417",
                width = 1937,
                height = 1135,
            ),
            MetCuratedArtworks.artworks.single { it.id == "11417" },
        )
        assertEquals(
            Artwork(
                source = ArtSource.Rijksmuseum,
                id = "200108369",
                title = "The Milkmaid",
                artist = "Johannes Vermeer",
                date = "c. 1660",
                medium = "canvas, oil paint (paint)",
                dimensions = "height 45.5 cm x width 41 cm",
                imageUrl = "https://iiif.micr.io/QkOGy/full/!3840,3840/0/default.jpg",
                thumbnailUrl = "https://iiif.micr.io/QkOGy/full/600,/0/default.jpg",
                objectUrl = "https://www.rijksmuseum.nl/en/collection/SK-A-2344",
                previewUrl = "https://iiif.micr.io/QkOGy/full/1200,/0/default.jpg",
                width = 3448,
                height = 3840,
            ),
            RijksmuseumCuratedArtworks.paintings.single { it.id == "200108369" },
        )
        val footbridge = "https://api.nga.gov/iiif/0b9cefb5-1ee4-401a-8154-8d4039191a28/full"
        assertEquals(
            Artwork(
                source = ArtSource.Nga,
                id = "74796",
                title = "The Japanese Footbridge",
                artist = "Claude Monet",
                date = "1899",
                medium = "Oil on canvas",
                dimensions = "81.3 x 101.6 cm (32 x 40 in.)",
                imageUrl = "$footbridge/!3840,3840/0/default.jpg",
                thumbnailUrl = "$footbridge/600,/0/default.jpg",
                objectUrl = "https://www.nga.gov/artworks/74796-japanese-footbridge",
                previewUrl = "$footbridge/1200,/0/default.jpg",
                width = 3840,
                height = 3096,
            ),
            NgaCuratedArtworks.artworks.first(),
        )
    }

    @Test
    fun aFrameAColourChartOrAPaperMarginIsNoPartOfAPicture() {
        // The Met's files of these show the frame, or the canvas on a stand beside a colour chart.
        assertTrue(MetCuratedArtworks.artworks.none { it.id in setOf("435702", "438102", "438117") })

        fun image(list: List<Artwork>, title: String) = list.single { title in it.title }.imageUrl.substringAfter("io/")
        val banquet = RijksmuseumCuratedArtworks.paintings.single { it.id == "200109366" }
        assertEquals(3840 to 1588, banquet.width to banquet.height)
        assertEquals(
            listOf(
                "stWFo/pct:4.2,9.2,91.6,81.6/!3840,3840/0/default.jpg",
                "ZfDYa/pct:4,6.8,92.2,86.8/!3840,3840/0/default.jpg",
                "Vdkkm/pct:8.2,10.5,82.4,79.8/!3840,3840/0/default.jpg",
            ),
            listOf(
                image(RijksmuseumCuratedArtworks.paintings, "Banquet at the Crossbowmen"),
                image(RijksmuseumCuratedArtworks.paintings, "Militia Company of District XI "),
                image(RijksmuseumCuratedArtworks.prints, "Kanbara: Evening Snow"),
            ),
        )
    }
}
