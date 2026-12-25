package com.mena97villalobos.theframer.gallery

import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CRD = "https://images.metmuseum.org/CRDImages"

private fun record(
    number: Int,
    publicDomain: Boolean = true,
    image: String = "$CRD/ep/original/$number.jpg",
): String = """
    {"objectID":$number,"isPublicDomain":$publicDomain,"primaryImage":"$image",
     "primaryImageSmall":"$CRD/ep/web-large/$number.jpg","title":"Work $number","artistDisplayName":"Artist $number",
     "objectDate":"1889","medium":"Oil on canvas","dimensions":"29 x 36 in.\r\nFramed: 42 x 62 in.",
     "objectURL":"https://www.metmuseum.org/art/collection/search/$number","tags":null}"""

private val HttpRequestData.isSearch: Boolean get() = url.encodedPath.endsWith("/search")

private val HttpRequestData.number: Int get() = url.encodedPath.substringAfterLast('/').toInt()

/** The Met, whose every search finds [numbers] and whose records are what [answer] says. */
private fun met(numbers: List<Int>, total: Int = numbers.size, answer: (Int) -> String = ::record) =
    FakeSource { request ->
        json(if (request.isSearch) """{"total":$total,"objectIDs":$numbers}""" else answer(request.number))
    }

class MetClientTest {
    @Test
    fun mapsAnObjectToAnArtwork() = runTest {
        val artwork = MetClient(met(listOf(436535)).http).works("wheat").single()

        assertEquals(
            Artwork(
                source = ArtSource.Met,
                id = "436535",
                title = "Work 436535",
                artist = "Artist 436535",
                date = "1889",
                medium = "Oil on canvas",
                dimensions = "29 x 36 in.",
                imageUrl = "$CRD/ep/original/436535.jpg",
                thumbnailUrl = "$CRD/ep/web-large/436535.jpg",
                objectUrl = "https://www.metmuseum.org/art/collection/search/436535",
            ),
            artwork,
        )
        assertEquals("The Metropolitan Museum of Art, Open Access", artwork.credit().source)
    }

    @Test
    fun searchAsksForOpenAccessPaintingsWithImages() = runTest {
        val source = met(emptyList())

        MetClient(source.http).works("  sunflowers  ")

        val url = source.request.url
        assertEquals("/public/collection/v1.1/search", url.encodedPath)
        assertEquals("sunflowers", url.parameters["q"])
        assertEquals("true", url.parameters["hasImages"])
        assertEquals("true", url.parameters["openAccess"])
        assertEquals("Paintings", url.parameters["medium"])
        assertNull(url.parameters["departmentId"])
    }

    @Test
    fun photographsSearchTheirDepartmentAndFeatureASearch() = runTest {
        val source = met(listOf(267087))

        val artwork = MetClient(source.http, MetScope.Photographs).works().single()

        assertEquals(ArtSource.MetPhotographs, artwork.source)
        val sent = source.requests.first().url.parameters
        assertEquals("19", sent["departmentId"])
        assertEquals("landscape", sent["q"])
        assertNull(sent["medium"])
    }

    @Test
    fun objectsInCopyrightWithoutAnImageOrGoneAreLeftOut() = runTest {
        val source = FakeSource { request ->
            when {
                request.isSearch -> json("""{"total":4,"objectIDs":[1,2,3,4]}""")
                request.number == 1 -> json(record(1, publicDomain = false))
                request.number == 2 -> json(record(2, image = ""))
                request.number == 3 -> json("""{"message":"ObjectID not found"}""", HttpStatusCode.NotFound)
                else -> json(record(4))
            }
        }

        val page = MetClient(source.http).pageOf("x")

        assertEquals(listOf("4"), page.artworks.map { it.id })
        assertEquals(0, page.failed)
    }

    @Test
    fun oneSearchServesFivePagesOfTwelve() = runTest {
        val source = met((1..60).toList(), total = 61)
        val client = MetClient(source.http)

        val pages = (0..4).map { client.pageOf("water", page = it) }

        assertEquals((1..60).map { "$it" }, pages.flatMap { page -> page.artworks.map { it.id } })
        assertTrue(pages.all { it.hasMore })
        assertEquals(1, source.requests.count { it.isSearch })
        client.pageOf("water", page = 5)
        assertEquals(listOf("0", "60"), source.requests.filter { it.isSearch }.map { it.url.parameters["offset"] })
    }

    @Test
    fun nothingFoundIsAnEmptyPage() = runTest {
        assertEquals(
            ArtPage(emptyList(), hasMore = false),
            MetClient(FakeSource("""{"total":0,"objectIDs":null}""").http).pageOf("zzzzqqq"),
        )
    }

    @Test
    fun aRefusalSaysTheMuseumIsBusy() = runTest {
        assertEquals(GalleryError.Busy, MetClient(FakeSource("", HttpStatusCode.Forbidden).http).failure("monet"))
    }

    @Test
    fun theFeaturedPaintingsComeWithTheApp() = runTest {
        val source = met(emptyList())

        val first = MetClient(source.http).pageOf()

        assertEquals(PAGE_SIZE, first.artworks.size)
        assertEquals("Wheat Field with Cypresses", first.artworks.first().title)
        assertTrue(first.hasMore)
        assertTrue(source.requests.isEmpty())
    }
}
