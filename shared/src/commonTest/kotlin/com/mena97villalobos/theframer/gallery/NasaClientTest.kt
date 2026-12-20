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

private const val ASSETS = "https://images-assets.nasa.gov/image"

private fun nasaItem(
    id: String,
    original: String = "$ASSETS/$id/$id~orig.jpg",
    width: Int? = 2800,
    height: Int? = 1400,
    description: String = "A nebula.",
    secondaryCreator: String? = "NASA/JPL-Caltech",
): String {
    val size = if (width != null && height != null) ""","width":$width,"height":$height""" else ""
    val creator = secondaryCreator?.let { ""","secondary_creator":"$it"""" } ?: ""
    return """
        {"data":[{"nasa_id":"$id","media_type":"image","title":"Item $id","description":"$description",
          "center":"JPL","date_created":"2011-08-10T21:00:09Z"$creator}],
         "links":[{"href":"$ASSETS/$id/$id~thumb.jpg","rel":"preview","render":"image"},
                  {"href":"$original","rel":"canonical","render":"image"$size}]}
    """.trimIndent()
}

private fun nasaPage(vararg items: String) = """{"collection":{"items":[${items.joinToString(",")}]}}"""

private class NasaFixture(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
    val requests = mutableListOf<HttpRequestData>()
    val client = NasaClient(
        HttpClient(
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) { configureGalleryClient() },
    )
}

class NasaClientTest {
    @Test
    fun mapsAnItemToAnArtwork() = runTest {
        val fixture = NasaFixture(nasaPage(nasaItem("PIA14417")))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("dumbbell")).value.single()

        assertEquals(ArtSource.Nasa, artwork.source)
        assertEquals("PIA14417", artwork.id)
        assertEquals("Item PIA14417", artwork.title)
        assertEquals("NASA/JPL-Caltech", artwork.artist)
        assertEquals("2011", artwork.date)
        assertEquals("2800 x 1400 px", artwork.dimensions)
        assertEquals("$ASSETS/PIA14417/PIA14417~orig.jpg", artwork.imageUrl)
        assertEquals("$ASSETS/PIA14417/PIA14417~thumb.jpg", artwork.thumbnailUrl)
        assertEquals("https://images.nasa.gov/details/PIA14417", artwork.objectUrl)
    }

    @Test
    fun searchAsksForImagesOnly() = runTest {
        val fixture = NasaFixture(nasaPage())

        fixture.client.search(" saturn rings ")

        val parameters = fixture.requests.single().url.parameters
        assertEquals("saturn rings", parameters["q"])
        assertEquals("image", parameters["media_type"])
    }

    @Test
    fun dropsTiffsSmallOriginalsAndCopyrightClaims() = runTest {
        val fixture = NasaFixture(
            nasaPage(
                nasaItem("keep"),
                nasaItem("tiff", original = "$ASSETS/tiff/tiff~orig.tif"),
                nasaItem("small", width = 1280, height = 720),
                nasaItem("owned", description = "Copyright Some Photographer"),
                nasaItem("symbol", secondaryCreator = "© Agency"),
            ),
        )

        val ids = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.map { it.id }

        assertEquals(listOf("keep"), ids)
    }

    @Test
    fun keepsAnOriginalOfUnknownSizeAfterKnownLandscapeOnes() = runTest {
        val fixture = NasaFixture(
            nasaPage(
                nasaItem("unknown", width = null, height = null),
                nasaItem("portrait", width = 2000, height = 3000),
                nasaItem("landscape"),
            ),
        )

        val ids = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.map { it.id }

        assertEquals(listOf("landscape", "unknown", "portrait"), ids)
    }

    @Test
    fun plainHttpLinksAreMadeHttps() = runTest {
        val plain = "http://images-assets.nasa.gov/image/a/a~orig.png"
        val fixture = NasaFixture(nasaPage(nasaItem("a", original = plain)))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.single()

        assertEquals("https://images-assets.nasa.gov/image/a/a~orig.png", artwork.imageUrl)
    }

    @Test
    fun withNoCreditTheCentreIsTheArtist() = runTest {
        val fixture = NasaFixture(nasaPage(nasaItem("a", secondaryCreator = null)))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.single()

        assertEquals("NASA JPL", artwork.artist)
    }

    @Test
    fun htmlInACreditBecomesPlainText() = runTest {
        val fixture = NasaFixture(nasaPage(nasaItem("a", secondaryCreator = "NASA/JPL-Caltech<br /> Animation: NOAO")))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.single()

        assertEquals("NASA/JPL-Caltech Animation: NOAO", artwork.artist)
    }

    @Test
    fun featuredIsCachedAndSearchesNebulae() = runTest {
        val fixture = NasaFixture(nasaPage(nasaItem("a")))

        fixture.client.featured()
        fixture.client.featured()

        assertEquals(NasaClient.FEATURED_TERM, fixture.requests.single().url.parameters["q"])
    }

    @Test
    fun blankSearchMakesNoRequest() = runTest {
        val fixture = NasaFixture(nasaPage())

        assertEquals(emptyList(), assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("  ")).value)
        assertEquals(0, fixture.requests.size)
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        val fixture = NasaFixture("{}", HttpStatusCode.InternalServerError)

        assertEquals(GalleryResult.Failure(GalleryError.Server), fixture.client.search("x"))
    }

    @Test
    fun theCreditCarriesNasasGuidelinesNotCc0() {
        assertEquals(true, ArtSource.Nasa.license.startsWith("NASA media usage guidelines"))
    }
}
