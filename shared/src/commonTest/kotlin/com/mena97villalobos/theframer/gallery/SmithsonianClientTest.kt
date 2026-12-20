package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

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

private fun payload(vararg rows: String) =
    """{"status":200,"responseCode":1,"response":{"rows":[${rows.joinToString(",")}],"rowCount":${rows.size}}}"""

private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, jsonHeaders)

private fun clientFor(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
    SmithsonianClient(HttpClient(MockEngine(handler)) { configureGalleryClient() }, apiKey = "TEST_KEY")

private fun success(result: GalleryResult<List<Artwork>>) = assertIs<GalleryResult.Success<List<Artwork>>>(result).value

class SmithsonianClientTest {
    @Test
    fun artistNamesLoseTheirNationalityAndDates() = runTest {
        val client = clientFor { json(payload(siRow(artist = "Paul Signac, French, 1863 - 1935"))) }

        assertEquals("Paul Signac", success(client.search("signac")).single().artist)
    }

    @Test
    fun mapsARowToAnArtwork() = runTest {
        val client = clientFor { json(payload(siRow())) }

        val artwork = success(client.search("landscape")).single()

        assertEquals(ArtSource.Smithsonian, artwork.source)
        assertEquals("saam_1967.56.28", artwork.id)
        assertEquals("Autumn Landscape", artwork.title)
        assertEquals("Louis M. Eilshemius", artwork.artist)
        assertEquals("ca. 1919", artwork.date)
        assertEquals("oil on paperboard", artwork.medium)
        assertEquals("9 5/8 x 12 5/8 in. (24.5 x 32.1 cm.)", artwork.dimensions)
        assertEquals("${DELIVERY}SAAM-1967.56.28_1&max=3840", artwork.imageUrl)
        assertEquals("${DELIVERY}SAAM-1967.56.28_1&max=600", artwork.thumbnailUrl)
        assertEquals("https://americanart.si.edu/collections/search/artwork/?id=7970", artwork.objectUrl)
        assertEquals("Smithsonian Open Access", artwork.credit().source)
    }

    @Test
    fun dropsRowsWithoutAFreeImage() = runTest {
        val client = clientFor {
            json(
                payload(
                    siRow("a", access = "Usage conditions apply"),
                    siRow("b", mediaType = "Audio"),
                    siRow("c", media = false),
                    siRow("d"),
                ),
            )
        }

        assertEquals(listOf("d"), success(client.search("sky")).map { it.id })
    }

    @Test
    fun sendsTheKeyRowsAndRestrictions() = runTest {
        var query: Parameters? = null
        val client = clientFor {
            query = it.url.parameters
            json(payload())
        }

        client.search("  sunset  ")

        assertEquals("TEST_KEY", query?.get("api_key"))
        assertEquals("20", query?.get("rows"))
        val q = query?.get("q").orEmpty()
        assertTrue(q.startsWith("(sunset) AND unit_code:(SAAM OR HMSG)"), q)
        assertTrue("online_media_type:Images" in q, q)
        assertTrue("object_type:\"Paintings\"" in q, q)
    }

    @Test
    fun featuredIsLandscapePaintingsInSaam() = runTest {
        var q = ""
        val client = clientFor {
            q = it.url.parameters["q"].orEmpty()
            json(payload(siRow()))
        }

        assertEquals(1, success(client.featured()).size)
        assertEquals(
            "landscape AND unit_code:SAAM AND online_media_type:Images AND object_type:\"Paintings\"",
            q,
        )
    }

    @Test
    fun theSearchTermCannotChangeTheQuery() = runTest {
        var q = ""
        val client = clientFor {
            q = it.url.parameters["q"].orEmpty()
            json(payload())
        }

        client.search("sky\" OR unit_code:NMNH) OR (x:y NOT api_key")

        assertTrue(q.startsWith("(sky AND unit AND code AND NMNH AND x AND y AND api AND key) AND unit_code:(SAAM"), q)
        assertTrue("\"" !in q.substringBefore(" AND online_media_type"), q)
    }

    @Test
    fun blankSearchMakesNoRequest() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            json(payload())
        }

        assertEquals(emptyList(), success(client.search("  ")))
        assertEquals(emptyList(), success(client.search("\"():")))
        assertEquals(0, calls)
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        val client = clientFor { respond("", HttpStatusCode.TooManyRequests) }

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.search("sky")).error)
        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.featured()).error)
    }

    @Test
    fun garbageBodyIsMalformed() = runTest {
        val client = clientFor { json("<html>") }

        assertEquals(GalleryError.Malformed, assertIs<GalleryResult.Failure>(client.search("sky")).error)
    }

    @Test
    fun aDroppedConnectionIsANetworkFailure() = runTest {
        val client = clientFor { throw java.io.IOException("offline") }

        assertEquals(GalleryError.Network, assertIs<GalleryResult.Failure>(client.search("sky")).error)
    }

    @Test
    fun neverMoreThanFourRequestsInFlight() = runTest {
        val counters = Mutex()
        var inFlight = 0
        var peak = 0
        val client = clientFor {
            counters.withLock {
                inFlight++
                peak = maxOf(peak, inFlight)
            }
            delay(20)
            counters.withLock { inFlight-- }
            json(payload())
        }

        coroutineScope { (1..12).map { n -> async { client.search("term$n") } }.forEach { it.await() } }

        assertTrue(peak in 2..4, "peak was $peak")
    }
}
