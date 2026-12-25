package com.mena97villalobos.theframer.gallery

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val CDN = "https://openaccess-cdn.clevelandart.org"

private fun record(
    number: String,
    license: String = "CC0",
    width: Int = 3400,
    height: Int = 2000,
    print: Boolean = true,
): String {
    val image = """"print":{"url":"$CDN/$number/${number}_print.jpg","width":"$width","height":"$height"},"""
    return """
        {"id":1,"accession_number":"$number","title":"Work $number","creation_date":"1906","technique":"oil on canvas",
         "measurements":"89 x 94 cm","url":"https://clevelandart.org/art/$number","share_license_status":"$license",
         "creators":[{"description":"Claude Monet (French, 1840–1926)","role":"artist"}],
         "images":{"annotation":null,${if (print) image else ""}
          "web":{"url":"$CDN/$number/${number}_web.jpg","width":"900","height":"530"},
          "full":{"url":"$CDN/$number/${number}_full.tif","width":"11966","height":"7990"}}}"""
}

private fun answer(vararg records: String, total: Int = records.size) =
    """{"info":{"total":$total},"data":[${records.joinToString(",")}]}"""

class ClevelandClientTest {
    @Test
    fun mapsARecordToAnArtwork() = runTest {
        val source = FakeSource(answer(record("1958.39")))

        assertEquals(
            Artwork(
                source = ArtSource.Cleveland,
                id = "1958.39",
                title = "Work 1958.39",
                artist = "Claude Monet",
                date = "1906",
                medium = "oil on canvas",
                dimensions = "89 x 94 cm",
                imageUrl = "$CDN/1958.39/1958.39_print.jpg",
                thumbnailUrl = "$CDN/1958.39/1958.39_web.jpg",
                objectUrl = "https://clevelandart.org/art/1958.39",
                width = 3400,
                height = 2000,
            ),
            ClevelandClient(source.http).works("monet").single(),
        )
    }

    @Test
    fun searchAsksForCc0PaintingsWithImagesAndOnlyTheFieldsItReads() = runTest {
        val source = FakeSource(answer())

        ClevelandClient(source.http).works("  water lilies ")

        val url = source.request.url
        assertEquals("/api/artworks/", url.encodedPath)
        assertEquals("water lilies", url.parameters["q"])
        assertEquals("1", url.parameters["cc0"])
        assertEquals("1", url.parameters["has_image"])
        assertEquals("Painting", url.parameters["type"])
        assertEquals(
            "id,accession_number,title,creation_date,technique,measurements,url,share_license_status,creators,images",
            url.parameters["fields"],
        )
        assertNull(url.parameters["highlight"])
    }

    @Test
    fun recordsThatAreNotCc0OrHaveNoPrintImageAreDropped() = runTest {
        val source = FakeSource(answer(record("a"), record("b", license = "Copyrighted"), record("c", print = false)))

        assertEquals(listOf("a"), ClevelandClient(source.http).works("x").map { it.id })
    }

    @Test
    fun aWorkWithoutACreatorIsByAnUnknownArtist() = runTest {
        val record = record("a").replace(Regex("""\{"description"[^}]*\}"""), "")

        assertEquals("Unknown artist", ClevelandClient(FakeSource(answer(record)).http).works("x").single().artist)
    }

    @Test
    fun wideWorksLeadBothTheHighlightsAndASearch() = runTest {
        val source = FakeSource(answer(record("tall", width = 2000, height = 3400), record("wide")))
        val client = ClevelandClient(source.http)

        assertEquals(listOf("wide", "tall"), client.works().map { it.id })
        assertEquals("1", source.request.url.parameters["highlight"])
        assertEquals(listOf("wide", "tall"), client.works("sea").map { it.id })
    }

    @Test
    fun pagesSkipWhatWasShownUntilTheTotal() = runTest {
        val source = FakeSource { request ->
            val skip = request.url.parameters["skip"]!!.toInt()
            json(answer(*Array(20) { record("${skip + it}") }, total = 40))
        }
        val client = ClevelandClient(source.http)

        assertEquals(true, client.pageOf("sea").hasMore)
        assertEquals("20", client.pageOf("sea", page = 1).artworks.first().id)
        assertEquals(false, client.pageOf("sea", page = 1).hasMore)
        assertEquals(listOf("0", "20"), source.requests.map { it.url.parameters["skip"] })
    }

    @Test
    fun drawingsAndPrintsAreTwoRequestsShownInTurn() = runTest {
        val source = FakeSource { request ->
            val type = request.url.parameters["type"]
            json(answer(record("$type 1"), record("$type 2"), total = if (type == "Print") 21 else 2))
        }

        val page = ClevelandClient(source.http, ClevelandScope.Drawings).pageOf("snow")

        assertEquals(listOf("Print 1", "Drawing 1", "Print 2", "Drawing 2"), page.artworks.map { it.id })
        assertEquals(ArtSource.ClevelandDrawings, page.artworks.first().source)
    }

    @Test
    fun oneTypeThatFailsLeavesTheOther() = runTest {
        val source = FakeSource { request ->
            val broken = request.url.parameters["type"] == "Print"
            if (broken) json("", HttpStatusCode.BadGateway) else json(answer(record("a")))
        }

        assertEquals(listOf("a"), ClevelandClient(source.http, ClevelandScope.Drawings).works("snow").map { it.id })
    }

    @Test
    fun featuredDrawingsAreTheOnesThatFillTheTv() = runTest {
        val source = FakeSource { request ->
            val name = "${request.url.parameters["type"]} ${request.url.parameters["q"]}"
            val records = listOf(
                record("$name fits"),
                record("$name tall", width = 2300, height = 3400),
                record("$name long", width = 3400, height = 1500),
                record("$name small", width = 2500, height = 1600),
            )
            json(answer(*records.toTypedArray()))
        }
        val client = ClevelandClient(source.http, ClevelandScope.Drawings)

        assertEquals(
            listOf("Print hokusai fits", "Print hiroshige fits", "Drawing watercolor fits"),
            client.works().map { it.id },
        )
        assertEquals(8, client.works("snow").size)
    }

    @Test
    fun aServerThatIsDownIsAFailure() = runTest {
        assertEquals(GalleryError.Server, ClevelandClient(FakeSource("", HttpStatusCode.BadGateway).http).failure("x"))
    }
}
