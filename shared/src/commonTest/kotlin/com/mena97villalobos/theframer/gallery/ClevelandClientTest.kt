package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun clevelandJson(
    accession: String,
    license: String = "CC0",
    width: Int = 3400,
    height: Int = 2000,
    withPrint: Boolean = true,
): String {
    val print = if (withPrint) {
        """"print":{"url":"https://cdn/$accession/print.jpg","width":"$width","height":"$height"},"""
    } else {
        ""
    }
    return """
        {"id":1,"accession_number":"$accession","title":"Painting $accession","creation_date":"1906",
         "technique":"oil on canvas","measurements":"89 x 94 cm","url":"https://clevelandart.org/art/$accession",
         "share_license_status":"$license","creators":[{"description":"Claude Monet (French, 1840–1926)"}],
         "images":{$print"web":{"url":"https://cdn/$accession/web.jpg","width":"900","height":"530"}}}
    """.trimIndent()
}

private fun page(vararg items: String) = """{"info":{"total":${items.size}},"data":[${items.joinToString(",")}]}"""

private class ClevelandFixture(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
    val requests = mutableListOf<HttpRequestData>()
    val client = ClevelandClient(
        HttpClient(
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) { configureGalleryClient() },
    )
}

class ClevelandClientTest {
    @Test
    fun mapsARecordToAnArtwork() = runTest {
        val fixture = ClevelandFixture(page(clevelandJson("1958.39")))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("monet")).value.single()

        assertEquals(ArtSource.Cleveland, artwork.source)
        assertEquals("1958.39", artwork.id)
        assertEquals("Painting 1958.39", artwork.title)
        assertEquals("Claude Monet", artwork.artist)
        assertEquals("1906", artwork.date)
        assertEquals("oil on canvas", artwork.medium)
        assertEquals("https://cdn/1958.39/print.jpg", artwork.imageUrl)
        assertEquals("https://cdn/1958.39/web.jpg", artwork.thumbnailUrl)
        assertEquals("https://clevelandart.org/art/1958.39", artwork.objectUrl)
    }

    @Test
    fun searchAsksForCc0PaintingsWithImages() = runTest {
        val fixture = ClevelandFixture(page())

        fixture.client.search("  water lilies ")

        val url = fixture.requests.single().url
        assertEquals("/api/artworks/", url.encodedPath)
        assertEquals("water lilies", url.parameters["q"])
        assertEquals("1", url.parameters["cc0"])
        assertEquals("1", url.parameters["has_image"])
        assertEquals("Painting", url.parameters["type"])
        assertEquals(null, url.parameters["highlight"])
    }

    @Test
    fun dropsRecordsThatAreNotCc0OrHaveNoPrintImage() = runTest {
        val fixture = ClevelandFixture(
            page(
                clevelandJson("a"),
                clevelandJson("b", license = "Copyrighted"),
                clevelandJson("c", withPrint = false),
            ),
        )

        val found = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value

        assertEquals(listOf("a"), found.map { it.id })
    }

    @Test
    fun featuredIsTheHighlightsWithLandscapeFirstAndIsCached() = runTest {
        val fixture = ClevelandFixture(
            page(
                clevelandJson("tall", width = 2000, height = 3400),
                clevelandJson("wide", width = 3400, height = 2000),
            ),
        )

        val first = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.featured()).value
        fixture.client.featured()

        assertEquals(listOf("wide", "tall"), first.map { it.id })
        assertEquals("1", fixture.requests.single().url.parameters["highlight"])
    }

    @Test
    fun failuresAreClassified() = runTest {
        val down = ClevelandFixture("", HttpStatusCode.BadGateway).client.search("x")
        val garbled = ClevelandFixture("""{"data":7}""").client.search("x")

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(down).error)
        assertEquals(GalleryError.Malformed, assertIs<GalleryResult.Failure>(garbled).error)
    }

    @Test
    fun blankSearchAsksNothing() = runTest {
        val fixture = ClevelandFixture(page())

        val result = fixture.client.search(" ")

        assertEquals(emptyList(), assertIs<GalleryResult.Success<List<Artwork>>>(result).value)
        assertTrue(fixture.requests.isEmpty())
    }
}
