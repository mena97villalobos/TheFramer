package com.mena97villalobos.theframer.gallery

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DELIVERY = "https://ids.si.edu/ids/deliveryService?id="

private fun siRow(
    recordId: String = "saam_1967.56.28",
    artist: String = "Louis M. Eilshemius, born Arlington, NJ 1864-died New York City 1941",
    access: String = "CC0",
    mediaType: String = "Images",
    media: Boolean = true,
) = """
    {"id":"ld1-1","title":"Autumn Landscape","unitCode":"SAAM","type":"edanmdm","url":"edanmdm:$recordId",
     "content":{
      "freetext":{
       "date":[{"label":"Date","content":"ca. 1919"}],
       "name":[{"label":"Artist","content":"$artist"}],
       "physicalDescription":[{"label":"Medium","content":"oil on paperboard"},
        {"label":"Dimensions","content":"9 5/8 x 12 5/8 in. (24.5 x 32.1 cm.)"}]},
      "descriptiveNonRepeating":{
       "guid":"http://n2t.net/ark:/65665/vk7e05f39d0","record_ID":"$recordId",
       "record_link":"https://americanart.si.edu/collections/search/artwork/?id=7970",
       "online_media":{"media":[${if (media) mediaJson(access, mediaType) else ""}],"mediaCount":1}}},
     "hash":"x"}
""".trimIndent()

private fun mediaJson(access: String, type: String) = """
    {"id":"media:SAAM-1967.56.28_1","type":"$type","idsId":"SAAM-1967.56.28_1","usage":{"access":"$access"},
     "width":6720,"height":5069,"content":"${DELIVERY}SAAM-1967.56.28_1",
     "thumbnail":"${DELIVERY}SAAM-1967.56.28_1",
     "resources":[{"label":"High-resolution JPEG","url":"https://ids.si.edu/ids/download?id=SAAM-1967.56.28_1.jpg",
      "width":3000,"height":2263},{"label":"Thumbnail Image","url":"https://ids.si.edu/ids/download?id=x_thumb"}]}
""".trimIndent()

private fun payload(vararg rows: String, total: Int = rows.size) =
    """{"status":200,"responseCode":1,"response":{"rows":[${rows.joinToString(",")}],"rowCount":$total}}"""

private fun clientOf(source: FakeSource) = SmithsonianClient(source.http, apiKey = "TEST_KEY")

private suspend fun found(vararg rows: String): List<Artwork> = clientOf(FakeSource(payload(*rows))).works("sky")

class SmithsonianClientTest {
    @Test
    fun mapsARowToAnArtwork() = runTest {
        assertEquals(
            Artwork(
                source = ArtSource.Smithsonian,
                id = "saam_1967.56.28",
                title = "Autumn Landscape",
                artist = "Louis M. Eilshemius",
                date = "ca. 1919",
                medium = "oil on paperboard",
                dimensions = "9 5/8 x 12 5/8 in. (24.5 x 32.1 cm.)",
                imageUrl = "${DELIVERY}SAAM-1967.56.28_1&max=3840",
                thumbnailUrl = "${DELIVERY}SAAM-1967.56.28_1&max=600",
                objectUrl = "https://americanart.si.edu/collections/search/artwork/?id=7970",
                previewUrl = "${DELIVERY}SAAM-1967.56.28_1&max=1200",
                width = 3000,
                height = 2263,
            ),
            found(siRow()).single(),
        )
    }

    @Test
    fun artistNamesLoseTheirNationalityAndDates() = runTest {
        assertEquals("Paul Signac", found(siRow(artist = "Paul Signac, French, 1863 - 1935")).single().artist)
    }

    @Test
    fun rowsWithoutAFreeImageAreDropped() = runTest {
        val rows = found(
            siRow("a", access = "Usage conditions apply"),
            siRow("b", mediaType = "Audio"),
            siRow("c", media = false),
            siRow("d"),
        )

        assertEquals(listOf("d"), rows.map { it.id })
    }

    @Test
    fun sendsTheKeyRowsAndRestrictions() = runTest {
        val source = FakeSource(payload())

        clientOf(source).works("  sunset  ")

        val sent = source.request.url.parameters
        assertEquals("TEST_KEY", sent["api_key"])
        assertEquals("20", sent["rows"])
        assertEquals(
            "(sunset) AND unit_code:(SAAM OR HMSG) AND online_media_type:Images AND object_type:\"Paintings\"",
            sent["q"],
        )
    }

    @Test
    fun featuredIsLandscapePaintingsInSaamRowAfterRow() = runTest {
        val source = FakeSource { request ->
            val start = request.url.parameters["start"]!!.toInt()
            json(payload(*Array(20) { siRow("saam_${start + it}") }, total = 40))
        }
        val client = clientOf(source)

        assertEquals("saam_20", client.works(page = 1).first().id)
        assertEquals(false, client.pageOf(page = 1).hasMore)
        assertEquals(
            setOf("landscape AND unit_code:SAAM AND online_media_type:Images AND object_type:\"Paintings\""),
            source.requests.map { it.url.parameters["q"] }.toSet(),
        )
    }

    @Test
    fun theSearchTermCannotChangeTheQuery() = runTest {
        val source = FakeSource(payload())

        clientOf(source).works("sky\" OR unit_code:NMNH) OR (x:y NOT api_key")

        val q = source.request.url.parameters["q"].orEmpty()
        assertTrue(q.startsWith("(sky AND unit AND code AND NMNH AND x AND y AND api AND key) AND unit_code:(SAAM"), q)
        assertTrue("\"" !in q.substringBefore(" AND online_media_type"), q)
    }

    @Test
    fun aSearchWithoutALetterAsksNothing() = runTest {
        val source = FakeSource(payload(siRow()))

        assertEquals(emptyList(), clientOf(source).works("\"():"))
        assertTrue(source.requests.isEmpty())
    }

    @Test
    fun aUsedUpKeyMeansBusy() = runTest {
        assertEquals(GalleryError.Busy, clientOf(FakeSource("", HttpStatusCode.TooManyRequests)).failure("sky"))
    }
}
