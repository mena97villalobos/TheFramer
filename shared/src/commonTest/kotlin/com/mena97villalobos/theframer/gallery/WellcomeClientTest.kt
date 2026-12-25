package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val IIIF = "https://iiif.wellcomecollection.org"

private fun image(
    id: String,
    license: String = "pdm",
    aspectRatio: Double = 1.5,
    contributors: String = """{"agent":{"label":"Kew Gardens","type":"Organisation"},"primary":false},
        {"agent":{"label":"Walter Hood Fitch","type":"Person"},"primary":true}""",
) = """
    {"id":"$id","aspectRatio":$aspectRatio,
     "locations":[{"url":"$IIIF/image/L$id/info.json","credit":"Wellcome Collection","license":{"id":"$license"}}],
     "source":{"id":"c2jj7zfd","title":"Curtis's botanical magazine.","contributors":[$contributors]}}"""

private fun answer(vararg images: String, pages: Int = 1) =
    """{"type":"ResultList","totalPages":$pages,"results":[${images.joinToString(",")}]}"""

private suspend fun found(vararg images: String): List<Artwork> =
    WellcomeClient(FakeSource(answer(*images)).http).works("x")

class WellcomeClientTest {
    @Test
    fun mapsAnImageToAnArtwork() = runTest {
        val artwork = found(image("a1")).single()

        assertEquals(ArtSource.Wellcome, artwork.source)
        assertEquals("a1", artwork.id)
        assertEquals("Curtis's botanical magazine", artwork.title)
        assertEquals("Walter Hood Fitch", artwork.artist)
        assertEquals("$IIIF/image/La1/full/!3840,3840/0/default.jpg", artwork.imageUrl)
        assertEquals("$IIIF/thumbs/La1/full/!1024,1024/0/default.jpg", artwork.thumbnailUrl)
        assertEquals(artwork.thumbnailUrl, artwork.previewUrl)
        assertEquals("https://wellcomecollection.org/works/c2jj7zfd/images?id=a1", artwork.objectUrl)
        assertEquals(PUBLIC_DOMAIN_MARK, artwork.credit().license)
    }

    @Test
    fun searchAsksOnlyForPublicDomainAndCc0() = runTest {
        val source = FakeSource(answer())

        WellcomeClient(source.http).works(" anatomy ")

        assertEquals("anatomy", source.request.url.parameters["query"])
        assertEquals("pdm,cc-0", source.request.url.parameters["locations.license"])
    }

    @Test
    fun eachArtworkCarriesItsOwnLicenceAndOthersAreDropped() = runTest {
        val artworks = found(image("pd"), image("zero", license = "cc-0"), image("by", license = "cc-by"))

        assertEquals(
            listOf("pd" to PUBLIC_DOMAIN_MARK, "zero" to CC0),
            artworks.map { it.id to it.credit().license },
        )
    }

    @Test
    fun landscapeImagesLead() = runTest {
        val ids = found(image("tall", aspectRatio = 0.6), image("wide", aspectRatio = 2.0)).map { it.id }

        assertEquals(listOf("wide", "tall"), ids)
    }

    @Test
    fun onlyAPersonIsNamedAsTheArtist() = runTest {
        val organisation = found(
            image("a", contributors = """{"agent":{"label":"Kew Gardens","type":"Organisation"}}"""),
        )
        val person = found(
            image("a", contributors = """{"agent":{"label":"Thévenin, Charles, 1764-1838.","type":"Person"}}"""),
        )

        assertEquals("Unknown artist", organisation.single().artist)
        assertEquals("Charles Thévenin", person.single().artist)
    }

    @Test
    fun theFeaturedSetIsASearchPageAfterPage() = runTest {
        val source = FakeSource { request ->
            json(answer(*Array(40) { image("p${request.url.parameters["page"]}-$it") }, pages = 2))
        }
        val client = WellcomeClient(source.http)

        assertEquals("p1-20", client.works(page = 1).first().id)
        assertEquals("p2-0", client.works(page = 2).first().id)
        assertEquals(false, client.pageOf(page = 3).hasMore)
        assertEquals(setOf<String?>("landscape"), source.requests.map { it.url.parameters["query"] }.toSet())
    }
}
