package com.mena97villalobos.theframer.gallery

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ASSETS = "https://images-assets.nasa.gov/image"

private fun link(id: String, name: String, rel: String, size: Pair<Int, Int>?): String {
    val pixels = size?.let { (width, height) -> ""","width":$width,"height":$height""" }.orEmpty()
    return """{"href":"$ASSETS/$id/$id~$name","rel":"$rel","render":"image"$pixels}"""
}

private fun item(
    id: String,
    original: Pair<Int, Int>? = 2800 to 1400,
    originalName: String = "orig.jpg",
    copies: Map<String, Pair<Int, Int>> = mapOf(
        "medium.jpg" to (1280 to 640),
        "small.jpg" to (640 to 320),
        "thumb.jpg" to (640 to 320),
        "large.jpg" to (1920 to 960),
    ),
    description: String = "A nebula.",
    credit: String? = "NASA/JPL-Caltech",
): String {
    val creator = credit?.let { ""","secondary_creator":"$it"""" }.orEmpty()
    val links = copies.map { (name, size) -> link(id, name, if (name == "thumb.jpg") "preview" else "alternate", size) }
    return """
        {"data":[{"nasa_id":"$id","media_type":"image","title":" Item $id","description":"$description",
          "center":"JPL","date_created":"2011-08-10T21:00:09Z"$creator}],
         "links":[${(links + link(id, originalName, "canonical", original)).joinToString(",")}]}"""
}

private fun answer(vararg items: String, total: Int = items.size) =
    """{"collection":{"metadata":{"total_hits":$total},"items":[${items.joinToString(",")}]}}"""

private suspend fun found(vararg items: String): List<Artwork> = NasaClient(FakeSource(answer(*items)).http).works("x")

class NasaClientTest {
    @Test
    fun mapsAnItemToAnArtwork() = runTest {
        assertEquals(
            Artwork(
                source = ArtSource.Nasa,
                id = "PIA14417",
                title = "Item PIA14417",
                artist = "NASA/JPL-Caltech",
                date = "2011",
                medium = "",
                dimensions = "",
                imageUrl = "$ASSETS/PIA14417/PIA14417~orig.jpg",
                thumbnailUrl = "$ASSETS/PIA14417/PIA14417~small.jpg",
                objectUrl = "https://images.nasa.gov/details/PIA14417",
                previewUrl = "$ASSETS/PIA14417/PIA14417~medium.jpg",
                width = 2800,
                height = 1400,
            ),
            found(item("PIA14417")).single(),
        )
    }

    @Test
    fun aPortraitTakesTheCopyThatIsWideEnough() = runTest {
        val copies = mapOf("small.jpg" to (426 to 640), "medium.jpg" to (853 to 1280), "large.jpg" to (1280 to 1920))

        val artwork = found(item("a", original = 4160 to 6240, copies = copies)).single()

        assertEquals("$ASSETS/a/a~medium.jpg", artwork.thumbnailUrl)
        assertEquals("$ASSETS/a/a~large.jpg", artwork.previewUrl)
    }

    @Test
    fun searchAsksForImagesOnly() = runTest {
        val source = FakeSource(answer())

        NasaClient(source.http).works(" saturn rings ")

        val sent = source.request.url.parameters
        assertEquals("saturn rings", sent["q"])
        assertEquals("image", sent["media_type"])
        assertEquals("1", sent["page"])
    }

    @Test
    fun itemsThatCannotBeUsedAreDropped() = runTest {
        val ids = found(
            item("keep"),
            item("tiff", originalName = "orig.tif"),
            item("small", original = 1280 to 720),
            item("owned", description = "Copyright Some Photographer"),
            item("symbol", credit = "© Agency"),
            item("volunteer", credit = "Image processing: A Volunteer CC BY NC SA 3.0"),
            item("dashes", description = "Enhanced image by A Volunteer (CC-NC-SA) based on images provided by NASA"),
            item("stamp", copies = mapOf("thumb.jpg" to (75 to 53))),
            item("lone", copies = emptyMap()),
        ).map { it.id }

        assertEquals(listOf("keep"), ids)
    }

    @Test
    fun anOriginalOfUnknownSizeCountsAsLargeWhenItHasALargeCopy() = runTest {
        val small = mapOf("small.jpg" to (640 to 360), "medium.jpg" to (1280 to 720))

        val artworks = found(item("large", original = null), item("unknown", original = null, copies = small))

        assertEquals(listOf("large"), artworks.map { it.id })
        assertEquals(0 to 0, artworks.single().let { it.width to it.height })
    }

    @Test
    fun widePicturesLeadAlsoWhenOnlyTheirCopiesSaySo() = runTest {
        val ids = found(
            item("tall", original = 2000 to 3000),
            item("wide"),
            item("alsoWide", original = null),
        ).map { it.id }

        assertEquals(listOf("wide", "alsoWide", "tall"), ids)
    }

    @Test
    fun plainHttpLinksAreMadeHttps() = runTest {
        val artwork = found(item("a").replace("https://", "http://")).single()

        assertTrue(listOf(artwork.imageUrl, artwork.thumbnailUrl, artwork.previewUrl).all { it.startsWith("https://") })
    }

    @Test
    fun theCreditIsPlainTextAndTheCentreWhereThereIsNone() = runTest {
        val html = found(item("a", credit = "NASA/JPL-Caltech<br /> Animation: NOAO")).single()

        assertEquals("NASA/JPL-Caltech Animation: NOAO", html.artist)
        assertEquals("NASA JPL", found(item("a", credit = null)).single().artist)
        assertTrue(html.credit().license.startsWith("NASA media usage guidelines"))
    }

    @Test
    fun theFeaturedSetComesWithTheAppAndNebulaeFollowIt() = runTest {
        val source = FakeSource { request ->
            val page = request.url.parameters["page"]
            json(answer(item("PIA13014"), *Array(20) { item("p$page-$it") }, total = 150))
        }
        val client = NasaClient(source.http)

        assertEquals("Soul Nebula", client.works().first().title)
        assertTrue(source.requests.isEmpty())
        val second = client.works(page = 1).map { it.id }
        assertTrue("p1-0" in second && "PIA13014" !in second, second.toString())
        assertEquals(false, client.pageOf(page = 3).hasMore)
        assertEquals(setOf<String?>("nebula"), source.requests.map { it.url.parameters["q"] }.toSet())
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        assertEquals(GalleryError.Server, NasaClient(FakeSource("{}", HttpStatusCode.BadGateway).http).failure("x"))
    }
}
