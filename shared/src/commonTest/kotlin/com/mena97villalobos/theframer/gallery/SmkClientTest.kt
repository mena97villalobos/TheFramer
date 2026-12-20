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

private const val IIIF = "https://iip.smk.dk/iiif/jp2/KMS1.tif.jp2"

private fun smkItem(
    number: String = "KMS1",
    publicDomain: Boolean = true,
    iiif: String = IIIF,
    native: String = "https://api.smk.dk/native/$number.jpg",
) = """
    {"object_number":"$number","public_domain":$publicDomain,"has_image":true,
     "titles":[{"title":"Et landskab","language":"dansk"}],
     "production":[{"creator":"Eckersberg, C.W.","creator_forename":"C.W.","creator_surname":"Eckersberg"}],
     "production_date":[{"period":"1830-1835","start":"1830-01-01T00:00:00.000Z"}],
     "image_thumbnail":"https://iip.smk.dk/thumb/$number.jpg","image_native":"$native",
     "image_iiif_id":"$iiif","image_width":3000,"image_height":2000,
     "frontend_url":"https://open.smk.dk/artwork/image/$number",
     "techniques":["olie"],"materials":["lærred"],
     "dimensions":[{"type":"height","value":"54","unit":"cm"},{"type":"width","value":81,"unit":"cm"}],
     "unknown":{"x":1}}
""".trimIndent()

private fun page(vararg items: String) =
    """{"offset":0,"rows":20,"found":${items.size},"items":[${items.joinToString(",")}]}"""

private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, jsonHeaders)

private fun clientFor(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): SmkClient =
    SmkClient(HttpClient(MockEngine(handler)) { configureGalleryClient() })

private fun success(result: GalleryResult<List<Artwork>>) = assertIs<GalleryResult.Success<List<Artwork>>>(result).value

class SmkClientTest {
    @Test
    fun mapsAnItemToAnArtwork() = runTest {
        val client = clientFor { json(page(smkItem())) }

        val artwork = success(client.search("landskab")).single()

        assertEquals(ArtSource.Smk, artwork.source)
        assertEquals("KMS1", artwork.id)
        assertEquals("Et landskab", artwork.title)
        assertEquals("Eckersberg, C.W.", artwork.artist)
        assertEquals("1830-1835", artwork.date)
        assertEquals("olie, lærred", artwork.medium)
        assertEquals("height 54 cm, width 81 cm", artwork.dimensions)
        assertEquals("$IIIF/full/!3840,3840/0/default.jpg", artwork.imageUrl)
        assertEquals("https://iip.smk.dk/thumb/KMS1.jpg", artwork.thumbnailUrl)
        assertEquals("https://open.smk.dk/artwork/image/KMS1", artwork.objectUrl)
    }

    @Test
    fun fallsBackToTheNativeImageWithoutAnIiifId() = runTest {
        val client = clientFor { json(page(smkItem(iiif = ""))) }

        val artwork = success(client.search("landskab")).single()

        assertEquals("https://api.smk.dk/native/KMS1.jpg", artwork.imageUrl)
    }

    @Test
    fun dropsItemsThatAreNotPublicDomainOrHaveNoImage() = runTest {
        val client = clientFor {
            json(page(smkItem("A", publicDomain = false), smkItem("B", iiif = "", native = ""), smkItem("C")))
        }

        assertEquals(listOf("C"), success(client.search("hav")).map { it.id })
    }

    @Test
    fun sendsTheFiltersRowsAndTerm() = runTest {
        var url = ""
        var query: Parameters? = null
        val client = clientFor {
            url = it.url.toString()
            query = it.url.parameters
            json(page())
        }

        client.search("  sol  ")

        assertTrue(url.startsWith("https://api.smk.dk/api/v1/art/search/?"), url)
        assertEquals("sol", query?.get("keys"))
        assertEquals("[has_image:true],[public_domain:true],[object_names:maleri]", query?.get("filters"))
        assertEquals("20", query?.get("rows"))
        assertEquals("0", query?.get("offset"))
        assertEquals("en", query?.get("lang"))
    }

    @Test
    fun featuredSearchesForLandscapes() = runTest {
        var keys: String? = null
        val client = clientFor {
            keys = it.url.parameters["keys"]
            json(page(smkItem()))
        }

        assertEquals(1, success(client.featured()).size)
        assertEquals("landskab", keys)
    }

    @Test
    fun theSearchTermCannotInjectFiltersOrOperators() = runTest {
        var query: Parameters? = null
        val client = clientFor {
            query = it.url.parameters
            json(page())
        }

        client.search("sol],[public_domain:false AND \"x\" OR NOT")

        assertEquals("sol public domain false x", query?.get("keys"))
        assertEquals("[has_image:true],[public_domain:true],[object_names:maleri]", query?.get("filters"))
    }

    @Test
    fun blankSearchMakesNoRequest() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            json(page())
        }

        assertEquals(emptyList(), success(client.search("   ")))
        assertEquals(emptyList(), success(client.search("[]\"")))
        assertEquals(0, calls)
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        val client = clientFor { respond("", HttpStatusCode.InternalServerError) }

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.search("sol")).error)
        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.featured()).error)
    }

    @Test
    fun garbageBodyIsMalformed() = runTest {
        val client = clientFor { json("not json at all") }

        assertEquals(GalleryError.Malformed, assertIs<GalleryResult.Failure>(client.search("sol")).error)
    }

    @Test
    fun aDroppedConnectionIsANetworkFailure() = runTest {
        val client = clientFor { throw java.io.IOException("offline") }

        assertEquals(GalleryError.Network, assertIs<GalleryResult.Failure>(client.search("sol")).error)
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
            json(page())
        }

        coroutineScope { (1..12).map { n -> async { client.search("term$n") } }.forEach { it.await() } }

        assertTrue(peak in 2..4, "peak was $peak")
    }
}
