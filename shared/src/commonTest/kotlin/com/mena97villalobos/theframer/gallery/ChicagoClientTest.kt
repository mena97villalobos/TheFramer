package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val IIIF = "https://www.artic.edu/iiif/2"

/** Trimmed from the live answer to "homer" on 2026-12-25. */
private const val AFTER_THE_HURRICANE = """
    {"_score":140.12422,"id":16776,"title":"After the Hurricane, Bahamas",
     "thumbnail":{"lqip":"data:image/gif;base64,R0lG","width":11777,"height":8265,"alt_text":"Watercolor, boat debris"},
     "date_display":"1899","artist_display":"Winslow Homer\nAmerican, 1836-1910",
     "dimensions":"37.2 × 54.2 cm (14 11/16 × 21 3/8 in.)","medium_display":"Transparent watercolor",
     "is_public_domain":true,"artist_title":"Winslow Homer","image_id":"b34de958-1cbe-065f-4941-c34f64d2b366"}"""

private fun record(
    id: Int,
    publicDomain: Boolean = true,
    imageId: String? = "img-$id",
    width: Int = 3000,
    height: Int = 2000,
): String = """
    {"id":$id,"title":"Work $id","artist_title":null,"artist_display":"Georges Seurat (French, 1859–1891)\nParis",
     "date_display":null,"image_id":${imageId?.let { "\"$it\"" }},"is_public_domain":$publicDomain,
     "thumbnail":{"width":$width,"height":$height}}"""

private fun answer(vararg records: String, pages: Int = 1) =
    """{"pagination":{"total":${records.size},"total_pages":$pages},"data":[${records.joinToString(",")}]}"""

class ChicagoClientTest {
    @Test
    fun mapsARecordToAnArtworkWithIiifImages() = runTest {
        val artwork = ChicagoClient(FakeSource(answer(AFTER_THE_HURRICANE)).http).works("homer").single()

        val image = "$IIIF/b34de958-1cbe-065f-4941-c34f64d2b366/full"
        assertEquals(
            Artwork(
                source = ArtSource.Chicago,
                id = "16776",
                title = "After the Hurricane, Bahamas",
                artist = "Winslow Homer",
                date = "1899",
                medium = "Transparent watercolor",
                dimensions = "37.2 × 54.2 cm (14 11/16 × 21 3/8 in.)",
                imageUrl = "$image/!3000,3000/0/default.jpg",
                thumbnailUrl = "$image/600,/0/default.jpg",
                objectUrl = "https://www.artic.edu/artworks/16776",
                previewUrl = "$image/1200,/0/default.jpg",
                width = 3000,
                height = 2105,
            ),
            artwork,
        )
    }

    @Test
    fun aScanIsAskedForInAWidthTheServerKnowsAndTheScanHas() {
        fun widths(scan: Int): List<String> {
            val size = ChicagoThumbnailDto(width = scan, height = 2916)
            val record = ChicagoArtworkDto(id = 1, imageId = "img", isPublicDomain = true, thumbnail = size)
            val artwork = record.toArtworkOrNull(ArtSource.Chicago)!!
            return listOf(artwork.thumbnailUrl, artwork.previewUrl).map { it.split('/')[7] }
        }

        assertEquals(listOf("600,", "1200,"), widths(2306))
        // The server answers 403 to 1200 px of this one, a hanging scroll.
        assertEquals(listOf("600,", "600,"), widths(798))
        assertEquals(listOf("400,", "400,"), widths(500))
        assertEquals(listOf("200,", "200,"), widths(150))
    }

    @Test
    fun aMissingArtistIsReadFromTheFirstLineOfTheirDescription() = runTest {
        assertEquals("Georges Seurat", ChicagoClient(FakeSource(answer(record(1))).http).works("x").single().artist)
    }

    @Test
    fun searchKeepsOnlyWorksWithEveryWordAndNeverSendsTheRankingParameter() = runTest {
        val source = FakeSource(answer())

        ChicagoClient(source.http).works(" water lilies ")

        val sent = source.request.url.parameters
        assertEquals("true", sent["query[bool][filter][0][term][is_public_domain]"])
        assertEquals("1", sent["query[bool][filter][1][terms][artwork_type_id][0]"])
        assertEquals("water lilies", sent["query[bool][must][0][multi_match][query]"])
        assertEquals("and", sent["query[bool][must][0][multi_match][operator]"])
        assertEquals("cross_fields", sent["query[bool][must][0][multi_match][type]"])
        assertEquals("title", sent["query[bool][must][0][multi_match][fields][0]"])
        assertEquals("thumbnail.alt_text", sent["query[bool][must][0][multi_match][fields][4]"])
        // Beside a filter it matches every work the museum has.
        assertNull(sent["q"])
        assertNull(sent["query[bool][filter][2][term][is_boosted]"])
    }

    @Test
    fun recordsWithoutAPublicDomainImageAreDropped() = runTest {
        val source = FakeSource(answer(record(1), record(2, publicDomain = false), record(3, imageId = null)))

        assertEquals(listOf("1"), ChicagoClient(source.http).works("x").map { it.id })
    }

    @Test
    fun wideWorksLeadASearchInTheMuseumsOrder() = runTest {
        val tall = record(1, width = 2000, height = 3000)
        val source = FakeSource(answer(tall, record(2), record(3, width = 2100, height = 2000), record(4)))

        assertEquals(listOf("2", "4", "1", "3"), ChicagoClient(source.http).works("x").map { it.id })
    }

    @Test
    fun featuredPaintingsAreTheBoostedOnesWithTheWideOnesFirst() = runTest {
        val source = FakeSource(answer(record(1, width = 2000, height = 3000), record(2)))

        assertEquals(listOf("2", "1"), ChicagoClient(source.http).works().map { it.id })

        val sent = source.request.url.parameters
        assertEquals("true", sent["query[bool][filter][2][term][is_boosted]"])
        assertEquals("100", sent["limit"])
        assertNull(sent["query[bool][must][0][multi_match][query]"])
    }

    @Test
    fun photographsAreTypeTwoAndFeatureASearch() = runTest {
        val source = FakeSource(answer(record(105101)))

        val artwork = ChicagoClient(source.http, ChicagoScope.Photographs).works().single()

        assertEquals(ArtSource.ChicagoPhotographs, artwork.source)
        val sent = source.request.url.parameters
        assertEquals("2", sent["query[bool][filter][1][terms][artwork_type_id][0]"])
        assertEquals("landscape", sent["query[bool][must][0][multi_match][query]"])
    }

    @Test
    fun drawingsAndPrintsAreSearchedInOneRequest() = runTest {
        val source = FakeSource(answer(AFTER_THE_HURRICANE))

        val artwork = ChicagoClient(source.http, ChicagoScope.Drawings).works("homer").single()

        assertEquals(ArtSource.ChicagoDrawings, artwork.source)
        val sent = source.request.url.parameters
        assertEquals("14", sent["query[bool][filter][1][terms][artwork_type_id][0]"])
        assertEquals("18", sent["query[bool][filter][1][terms][artwork_type_id][1]"])
    }

    @Test
    fun featuredDrawingsKeepTheirOwnOrderWhateverTheAnswers() = runTest {
        // The live answer puts them in an order of its own, and a work can leave the collection.
        val source = FakeSource(answer(record(38666), record(25613), record(16776, width = 2100, height = 3000)))

        val works = ChicagoClient(source.http, ChicagoScope.Drawings).works()

        assertEquals(listOf("16776", "25613", "38666"), works.map { it.id })
        assertEquals("/api/v1/artworks", source.request.url.encodedPath)
        assertEquals(39, source.request.url.parameters["ids"]!!.split(',').toSet().size)
    }

    @Test
    fun theNextPageIsTheMuseumsNextOneUntilItsLast() = runTest {
        val source = FakeSource { request ->
            val page = request.url.parameters["page"]!!.toInt()
            json(answer(*Array(20) { record(page * 100 + it) }, pages = 2))
        }
        val client = ChicagoClient(source.http)

        assertEquals(true, client.pageOf("sea").hasMore)
        assertEquals("200", client.pageOf("sea", page = 1).artworks.first().id)
        assertEquals(false, client.pageOf("sea", page = 1).hasMore)
        assertEquals(listOf("1", "2"), source.requests.map { it.url.parameters["page"] })
    }

    @Test
    fun aSearchStopsWhereTheApiRefusesToGoOn() = runTest {
        val source = FakeSource { request ->
            val page = request.url.parameters["page"]!!.toInt()
            json(answer(*Array(20) { record(page * 100 + it) }, pages = 400))
        }
        val client = ChicagoClient(source.http)

        assertEquals(true, client.pageOf("a", page = 48).hasMore)
        assertEquals(false, client.pageOf("a", page = 49).hasMore)
    }

    @Test
    fun nothingFoundIsAnEmptyPage() = runTest {
        val source = FakeSource("""{"preference":null,"pagination":{"total":0,"limit":20,"total_pages":0},"data":[]}""")

        assertEquals(ArtPage(emptyList(), hasMore = false), ChicagoClient(source.http).pageOf("zzqxjv"))
    }
}
