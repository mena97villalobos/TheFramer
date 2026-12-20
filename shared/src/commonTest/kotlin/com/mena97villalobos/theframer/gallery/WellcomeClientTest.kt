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

private const val IIIF = "https://iiif.wellcomecollection.org/image"

private fun wellcomeImage(
    id: String,
    work: String = "c2jj7zfd",
    license: String = "pdm",
    aspectRatio: Double = 1.5,
    contributors: String = """{"agent":{"label":"Kew Gardens","type":"Organisation"},"primary":false},
        {"agent":{"label":"Walter Hood Fitch","type":"Person"},"primary":true}""",
) = """
    {"id":"$id","aspectRatio":$aspectRatio,
     "locations":[{"url":"$IIIF/L$id/info.json","license":{"id":"$license"}}],
     "source":{"id":"$work","title":"Curtis's botanical magazine.","contributors":[$contributors]}}
""".trimIndent()

private fun wellcomePage(vararg items: String) = """{"results":[${items.joinToString(",")}]}"""

private class WellcomeFixture(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
    val requests = mutableListOf<HttpRequestData>()
    val client = WellcomeClient(
        HttpClient(
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) { configureGalleryClient() },
    )
}

class WellcomeClientTest {
    @Test
    fun mapsAnImageToAnArtwork() = runTest {
        val fixture = WellcomeFixture(wellcomePage(wellcomeImage("a1")))

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("orchid")).value.single()

        assertEquals(ArtSource.Wellcome, artwork.source)
        assertEquals("a1", artwork.id)
        assertEquals("Curtis's botanical magazine", artwork.title)
        assertEquals("Walter Hood Fitch", artwork.artist)
        assertEquals("$IIIF/La1/full/!3840,3840/0/default.jpg", artwork.imageUrl)
        assertEquals("$IIIF/La1/full/400,/0/default.jpg", artwork.thumbnailUrl)
        assertEquals("https://wellcomecollection.org/works/c2jj7zfd/images?id=a1", artwork.objectUrl)
        assertEquals(PUBLIC_DOMAIN_MARK, artwork.credit().license)
    }

    @Test
    fun searchAsksOnlyForPublicDomainAndCc0() = runTest {
        val fixture = WellcomeFixture(wellcomePage())

        fixture.client.search(" anatomy ")

        val parameters = fixture.requests.single().url.parameters
        assertEquals("anatomy", parameters["query"])
        assertEquals("pdm,cc-0", parameters["locations.license"])
    }

    @Test
    fun eachArtworkCarriesItsOwnLicenceAndOthersAreDropped() = runTest {
        val fixture = WellcomeFixture(
            wellcomePage(
                wellcomeImage("pd"),
                wellcomeImage("zero", license = "cc-0"),
                wellcomeImage("by", license = "cc-by"),
            ),
        )

        val artworks = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value

        assertEquals(listOf("pd", "zero"), artworks.map { it.id })
        assertEquals(listOf(PUBLIC_DOMAIN_MARK, CC0), artworks.map { it.credit().license })
    }

    @Test
    fun imagesOfOneWorkKeepDistinctKeys() = runTest {
        val fixture = WellcomeFixture(wellcomePage(wellcomeImage("a"), wellcomeImage("b")))

        val keys = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.map { it.key }

        assertEquals(2, keys.toSet().size)
    }

    @Test
    fun landscapeImagesLead() = runTest {
        val fixture = WellcomeFixture(
            wellcomePage(wellcomeImage("tall", aspectRatio = 0.6), wellcomeImage("wide", aspectRatio = 2.0)),
        )

        val ids = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.map { it.id }

        assertEquals(listOf("wide", "tall"), ids)
    }

    @Test
    fun anOrganisationIsNotNamedAsTheArtist() = runTest {
        val fixture = WellcomeFixture(
            wellcomePage(
                wellcomeImage("a", contributors = """{"agent":{"label":"Kew Gardens","type":"Organisation"}}"""),
            ),
        )

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.single()

        assertEquals("Unknown artist", artwork.artist)
    }

    @Test
    fun anArtistLosesATrailingFullStop() = runTest {
        val fixture = WellcomeFixture(
            wellcomePage(wellcomeImage("a", contributors = """{"agent":{"label":"Matsuzaki.","type":"Person"}}""")),
        )

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(fixture.client.search("x")).value.single()

        assertEquals("Matsuzaki", artwork.artist)
    }

    @Test
    fun featuredIsCached() = runTest {
        val fixture = WellcomeFixture(wellcomePage(wellcomeImage("a")))

        fixture.client.featured()
        fixture.client.featured()

        assertEquals(WellcomeClient.FEATURED_TERM, fixture.requests.single().url.parameters["query"])
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        val fixture = WellcomeFixture("{}", HttpStatusCode.BadGateway)

        assertEquals(GalleryResult.Failure(GalleryError.Server), fixture.client.search("x"))
    }
}
