package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val IMAGES = "https://img.artsmia.org/web_objects_cache"

/** A work as the search sends it. The folder's backslashes are written twice, for JSON. */
private fun work(
    id: Int = 10436,
    artist: String = "Claude Monet",
    rights: String = "Public Domain",
    display: String = "Full",
    size: Pair<Int, Int> = 6614 to 3990,
    file: String = ""","Primary_RenditionNumber":"mia_4000303.jpg"""",
    country: String = "France",
) = """
    {"_index":"objects2","_id":"$id","_source":{"id":$id,"title":"Grainstack, Sun in the Mist","artist":"$artist",
      "country":"$country","dated":"1891","medium":"Oil on canvas",
      "dimension":"23 5/8 x 39 1/2in. (60 x 100.3cm)\r\n33 x 48 3/4 x 3 7/8 in. (outer frame)",
      "rights_type":"$rights","image":"valid","image_width":${size.first},"image_height":${size.second},
      "Rights_Image_Display":"$display","Cache_Location":"010000\\400\\30\\10436"$file}}"""

private fun answer(vararg works: String, total: Int = works.size): String {
    val hits = works.joinToString(",")
    return """{"hits":{"total":{"value":$total,"relation":"eq"},"hits":[$hits]},"aggregations":{"a":{}}}"""
}

private suspend fun found(vararg works: String): List<Artwork> =
    MiaClient(FakeSource(answer(*works)).http).works("x")

class MiaClientTest {
    @Test
    fun mapsAWorkToAnArtwork() = runTest {
        val image = "$IMAGES/010000/400/30/10436/mia_4000303"

        assertEquals(
            Artwork(
                source = ArtSource.Mia,
                id = "10436",
                title = "Grainstack, Sun in the Mist",
                artist = "Claude Monet",
                date = "1891",
                medium = "Oil on canvas",
                dimensions = "23 5/8 x 39 1/2in. (60 x 100.3cm)",
                imageUrl = "${image}_full.jpg",
                thumbnailUrl = "${image}_800.jpg",
                objectUrl = "https://collections.artsmia.org/art/10436",
                license = PUBLIC_DOMAIN,
                width = 6614,
                height = 3990,
            ),
            found(work()).single(),
        )
    }

    @Test
    fun theWholeQueryIsAPathOfItsOwn() = runTest {
        val source = FakeSource(answer())

        MiaClient(source.http).works("Édouard Vuillard")

        assertEquals(
            "https://search.artsmia.org/%C3%A9douard%20vuillard%20classification:Paintings%20" +
                "rights_type:%22Public%20Domain%22%20image:valid?size=40&from=0",
            source.request.url.toString(),
        )
    }

    @Test
    fun whatTheQueryLanguageWouldReadAsACommandIsTakenOut() = runTest {
        val source = FakeSource(answer())

        MiaClient(source.http).works("""monet: "sea" (NOT/OR) *""")

        val path = source.request.url.segments.single()
        assertEquals("monet sea not or classification:Paintings", path.substringBefore(" rights"))
    }

    @Test
    fun aQueryWithoutWordsAsksNothing() = runTest {
        val source = FakeSource(answer(work()))

        assertEquals(emptyList(), MiaClient(source.http).works("?! *"))
        assertEquals(0, source.requests.size)
    }

    @Test
    fun theFeaturedWorksAreAskedForByIdAndTheirTotalIsANumber() = runTest {
        val source = FakeSource("""{"hits":{"total":32,"hits":[${work(1414)},${work(10435)}]}}""")

        val page = MiaClient(source.http).pageOf()

        assertEquals(listOf("1414", "10435"), page.artworks.map { it.id })
        assertEquals(false, page.hasMore)
        assertEquals("ids", source.request.url.segments.first())
        assertEquals(32, source.request.url.segments.last().split(",").distinct().size)
    }

    @Test
    fun onlyLargePicturesTheMuseumGivesAwayWholeAreKept() = runTest {
        val works = found(
            work(1),
            work(2, rights = "Copyright Protected"),
            work(3, display = "Thumbnail"),
            work(4, size = 2999 to 2000),
            work(5, file = ""),
            work(6, file = ""","Primary_RenditionNumber":null"""),
        )

        assertEquals(listOf("1"), works.map { it.id })
    }

    @Test
    fun thePublisherIsNotPartOfTheArtistsName() = runTest {
        assertEquals("Utagawa Hiroshige", found(work(artist = "Utagawa Hiroshige; Publisher: X")).single().artist)
        assertEquals("Unknown artist", found(work(artist = "")).single().artist)
    }

    @Test
    fun aPlaceIsNotAnArtist() = runTest {
        // As the museum wrote them on 2026-12-25 where nobody is known.
        val places = listOf("Japan" to "Japan", "India (Mewar)" to "India", "Persia (Iran)" to "Iran")

        places.forEach { (artist, country) ->
            assertEquals("Unknown artist", found(work(artist = artist, country = country)).single().artist, artist)
        }
        assertEquals("Malwa School", found(work(artist = "Malwa School", country = "India")).single().artist)
    }

    @Test
    fun widePaintingsLeadAndTheTotalSaysWhetherThereAreMore() = runTest {
        val source = FakeSource(answer(work(1, size = 3000 to 4000), work(2), total = 41))
        val client = MiaClient(source.http)

        assertEquals(listOf("2", "1"), client.works("winter").map { it.id })
        assertEquals("40", source.requests.last().url.parameters["from"])
        assertEquals(2, source.requests.size)
    }
}
