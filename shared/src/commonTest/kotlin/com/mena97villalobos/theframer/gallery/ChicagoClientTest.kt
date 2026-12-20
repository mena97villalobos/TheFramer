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

private fun chicagoJson(
    id: Int,
    publicDomain: Boolean = true,
    imageId: String? = "img-$id",
    width: Int = 3000,
    height: Int = 2000,
): String {
    val image = imageId?.let { "\"$it\"" } ?: "null"
    return """
        {"id":$id,"title":"Painting $id","artist_title":"Georges Seurat",
         "artist_display":"Georges Seurat\nFrench, 1859–1891","date_display":"1884","medium_display":"Oil on canvas",
         "dimensions":"207.5 × 308.1 cm","image_id":$image,"is_public_domain":$publicDomain,
         "thumbnail":{"width":$width,"height":$height}}
    """.trimIndent()
}

private fun chicagoPage(vararg items: String) =
    """{"pagination":{"total":${items.size}},"data":[${items.joinToString(",")}]}"""

private class ChicagoFixture(
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
    scope: ChicagoScope = ChicagoScope.Paintings,
) {
    val requests = mutableListOf<HttpRequestData>()
    val client = ChicagoClient(
        HttpClient(
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) { configureGalleryClient() },
        scope = scope,
    )
}

class ChicagoClientTest {
    @Test
    fun mapsARecordToAnArtworkWithIiifImages() = runTest {
        val fixture = ChicagoFixture(chicagoPage(chicagoJson(27992)))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("seurat")).value.single()

        assertEquals(ArtSource.Chicago, artwork.source)
        assertEquals("27992", artwork.id)
        assertEquals("Georges Seurat", artwork.artist)
        assertEquals("1884", artwork.date)
        assertEquals("https://www.artic.edu/iiif/2/img-27992/full/!3000,3000/0/default.jpg", artwork.imageUrl)
        assertEquals("https://www.artic.edu/iiif/2/img-27992/full/400,/0/default.jpg", artwork.thumbnailUrl)
        assertEquals("https://www.artic.edu/artworks/27992", artwork.objectUrl)
    }

    @Test
    fun searchFiltersToPublicDomainPaintings() = runTest {
        val fixture = ChicagoFixture(chicagoPage())

        fixture.client.search(" water lilies ")

        val parameters = fixture.requests.single().url.parameters
        assertEquals("water lilies", parameters["q"])
        assertEquals("true", parameters["query[bool][must][][term][is_public_domain]"])
        assertEquals("1", parameters["query[bool][must][][term][artwork_type_id]"])
        assertEquals(null, parameters["query[bool][must][][term][is_boosted]"])
        assertTrue(parameters["fields"].orEmpty().contains("image_id"))
    }

    @Test
    fun dropsRecordsWithoutAPublicDomainImage() = runTest {
        val fixture = ChicagoFixture(
            chicagoPage(chicagoJson(1), chicagoJson(2, publicDomain = false), chicagoJson(3, imageId = null)),
        )

        val found = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value

        assertEquals(listOf("1"), found.map { it.id })
    }

    @Test
    fun featuredIsBoostedWithLandscapeFirstAndIsCached() = runTest {
        val fixture = ChicagoFixture(chicagoPage(chicagoJson(1, width = 2000, height = 3000), chicagoJson(2)))

        val first = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.featured()).value
        fixture.client.featured()

        assertEquals(listOf("2", "1"), first.map { it.id })
        assertEquals("true", fixture.requests.single().url.parameters["query[bool][must][][term][is_boosted]"])
    }

    @Test
    fun failuresAreClassified() = runTest {
        assertEquals(
            GalleryError.Server,
            assertIs<GalleryResult.Failure>(ChicagoFixture("", HttpStatusCode.Forbidden).client.search("x")).error,
        )
        assertEquals(
            GalleryError.Malformed,
            assertIs<GalleryResult.Failure>(ChicagoFixture("""{"data":"no"}""").client.search("x")).error,
        )
    }

    @Test
    fun blankSearchAsksNothing() = runTest {
        val fixture = ChicagoFixture(chicagoPage())

        val result = fixture.client.search("")

        assertEquals(emptyList(), assertIs<GalleryResult.Success<List<Artwork>>>(result).value)
        assertTrue(fixture.requests.isEmpty())
    }

    @Test
    fun photographsAskForTypeTwoAndFeatureALandscapeSearch() = runTest {
        val fixture = ChicagoFixture(chicagoPage(chicagoJson(105101)), scope = ChicagoScope.Photographs)

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.featured()).value.single()

        assertEquals(ArtSource.ChicagoPhotographs, artwork.source)
        val parameters = fixture.requests.single().url.parameters
        assertEquals("2", parameters["query[bool][must][][term][artwork_type_id]"])
        assertEquals("landscape", parameters["q"])
        assertEquals(null, parameters["query[bool][must][][term][is_boosted]"])
    }
}
