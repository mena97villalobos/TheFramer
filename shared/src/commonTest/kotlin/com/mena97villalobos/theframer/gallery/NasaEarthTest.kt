package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val ASSETS = "https://images-assets.nasa.gov/image"
private const val PHRASE = "pictured from the International Space Station as it orbited"

/** An item as the API sends it. [caption] is what follows the photograph's number and day in its description. */
private fun item(
    id: String = "iss072e519565",
    title: String = " $id",
    caption: String = "Riyadh, Saudi Arabia, is pictured from the International Space Station.",
    size: Pair<Int, Int> = 8256 to 5504,
) = """
    {"data":[{"nasa_id":"$id","center":"JSC","date_created":"2025-01-22T00:00:00Z","media_type":"image",
       "title":"$title","description":"$id (Jan. 22, 2025) --- $caption"}],
     "links":[{"href":"$ASSETS/$id/$id~orig.jpg","rel":"canonical","width":${size.first},"height":${size.second}},
       {"href":"$ASSETS/$id/$id~medium.jpg","rel":"alternate","width":1280,"height":853},
       {"href":"$ASSETS/$id/$id~small.jpg","rel":"alternate","width":640,"height":427}]}"""

private fun answer(vararg items: String, total: Int = items.size) =
    """{"collection":{"metadata":{"total_hits":$total},"items":[${items.joinToString(",")}]}}"""

private suspend fun found(vararg items: String): List<Artwork> =
    NasaEarth(FakeSource(answer(*items)).http).search("desert", 0).artworks

private suspend fun titleOf(title: String, caption: String): String =
    found(item(title = title, caption = caption)).single().title

class NasaEarthTest {
    @Test
    fun aPhotographWithoutATitleIsNamedByItsCaption() = runTest {
        val riyadh = found(item()).single()

        assertEquals(ArtSource.NasaEarth, riyadh.source)
        assertEquals("Riyadh, Saudi Arabia", riyadh.title)
        assertEquals("NASA Johnson Space Center", riyadh.artist)
        assertEquals("2025", riyadh.date)
        assertEquals("$ASSETS/iss072e519565/iss072e519565~orig.jpg", riyadh.imageUrl)
        assertEquals(8256 to 5504, riyadh.width to riyadh.height)
    }

    @Test
    fun captionsAreCutWhereTheyStartToSayFromWhere() = runTest {
        val lights = "The night lights of Tokyo, Japan, are pictured from the station as it orbited 261 miles above."
        val etna = "Mount Etna, an active volcano, is prominently featured in this photograph. It lies in Sicily."
        val lakes = "Lakes (from left) Tekapo, Pukaki, and Ohau are seen from the space station."

        assertEquals("The night lights of Tokyo, Japan", titleOf("iss064e038775", lights))
        assertEquals("Mount Etna, an active volcano", titleOf("Earth observation taken by Expedition 68 crew", etna))
        assertEquals("Lakes Tekapo, Pukaki, and Ohau", titleOf("EHDC7", lakes))
    }

    @Test
    fun aLongSubjectIsCutAtItsFirstComma() = runTest {
        val long = "The snow-capped peaks of two volcanoes on Hawaii, Mauna Loa, an active volcano, and Mauna Kea, a " +
            "dormant one, are pictured from the space station."

        assertEquals("The snow-capped peaks of two volcanoes on Hawaii", titleOf("iss068e033632", long))
    }

    @Test
    fun aRealTitleStaysAndACaptionWithoutASubjectGivesAPlainOne() = runTest {
        val soaring = "The International Space Station was soaring 257 miles above the Bahamas."

        assertEquals("The Swiss Alps", titleOf(" The Swiss Alps ", soaring))
        assertEquals("Mount Fuji", titleOf("Mount Fuji is pictured from the International Space Station", soaring))
        assertEquals("Earth from orbit", titleOf("iss067e290699", soaring))
    }

    @Test
    fun onlyWidePhotographsOfTheEarthAsLargeAsTheTvAreKept() = runTest {
        val works = found(
            item("iss001e1"),
            item("iss001e2", size = 3839 to 2559),
            item("iss001e3", size = 5504 to 8256),
            item("jsc2016e042350"),
            item("iss001e4", title = "Astronaut Suni Williams displays science hardware"),
            item("iss001e5", caption = "The Soyuz MS-24 spacecraft is pictured docked to the station."),
        )

        assertEquals(listOf("iss001e1"), works.map { it.id })
    }

    @Test
    fun aSearchAddsTheWordsOfTheCaptionsAndPages() = runTest {
        val source = FakeSource(answer(item(), total = 277))

        val page = NasaEarth(source.http).search("coast", 1)

        assertEquals("coast $PHRASE", source.request.url.parameters["q"])
        assertEquals("2", source.request.url.parameters["page"])
        assertEquals(true, page.hasMore)
        assertEquals(false, NasaEarth(source.http).search("coast", 2).hasMore)
    }

    @Test
    fun aPlaceTheCaptionsNameInOtherWordsIsAskedForOnItsOwn() = runTest {
        val source = FakeSource { request ->
            json(if (request.url.parameters["q"] == "bahamas") answer(item()) else answer(total = 0))
        }

        val page = NasaEarth(source.http).search("bahamas", 0)

        assertEquals(listOf("bahamas $PHRASE", "bahamas"), source.requests.map { it.url.parameters["q"] })
        assertEquals(1, page.artworks.size)
    }

    @Test
    fun aBundledPictureHasItsThreeCopies() = runTest {
        val list = """
            {"fields":["id","title","credit","date","width","height","keywords"],"featured":["iss070e006918"],
             "items":[["iss070e006918","The Sonoran Desert, Mexico","NASA Johnson Space Center","2023",5568,3712,""]]}
        """

        val desert = BundledWorks(::earthPicture) { list }.find("").single()

        assertEquals("$ASSETS/iss070e006918/iss070e006918~orig.jpg", desert.imageUrl)
        assertEquals("$ASSETS/iss070e006918/iss070e006918~medium.jpg", desert.previewUrl)
        assertEquals("$ASSETS/iss070e006918/iss070e006918~small.jpg", desert.thumbnailUrl)
        assertEquals("https://images.nasa.gov/details/iss070e006918", desert.objectUrl)
        assertEquals("2023", desert.date)
    }
}
