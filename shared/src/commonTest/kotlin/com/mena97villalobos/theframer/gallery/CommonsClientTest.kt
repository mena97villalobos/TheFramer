package com.mena97villalobos.theframer.gallery

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val THUMBS = "https://thumb.wikimedia.org/wikipedia/commons/thumb/8/86"
private const val LOFOTEN = "Lofoten%2C_Norway_%28Unsplash%29.jpg"

/** A page as the API sends it. */
private fun page(
    id: Long,
    index: Int = 1,
    title: String = "File:Lofoten, Norway (Unsplash).jpg",
    license: String? = "cc0",
    size: Pair<Int, Int> = 5059 to 3373,
    thumb: String = "$THUMBS/$LOFOTEN/500px-$LOFOTEN?utm_source=commons.wikimedia.org&utm_campaign=api",
): String {
    val rights = license?.let { """,'License':{'value':'$it'}""" }.orEmpty()
    return """
        {'pageid':$id,'ns':6,'title':'$title','index':$index,'imageinfo':[{'size':40915172,
          'width':${size.first},'height':${size.second},'thumburl':'$thumb','thumbwidth':500,
          'url':'https://upload.wikimedia.org/original.jpg',
          'descriptionurl':'https://commons.wikimedia.org/wiki/$id',
          'extmetadata':{'ObjectName':{'value':'Lofoten, Norway (Unsplash)','source':'x'},
            'DateTimeOriginal':{'value':'2017-05-08'},'Artist':{'value':'Johannes Groll'}$rights}}]}
    """.replace('\'', '"')
}

private fun answer(vararg pages: String, rest: String = "") =
    """{"batchcomplete":true$rest,"query":{"searchinfo":{"totalhits":9},"pages":[${pages.joinToString(",")}]}}"""

private const val NEXT = ""","continue":{"gsroffset":50,"continue":"gsroffset||"}"""

private fun photographs(source: FakeSource) = CommonsClient(source.http, CommonsScope.Photographs)

private suspend fun found(vararg pages: String): List<Artwork> = photographs(FakeSource(answer(*pages))).works("norway")

class CommonsClientTest {
    @Test
    fun mapsAPageToAnArtworkWithReadyMadeCopies() = runTest {
        assertEquals(
            Artwork(
                source = ArtSource.CommonsPhotographs,
                id = "61797653",
                title = "Lofoten, Norway",
                artist = "Johannes Groll",
                date = "2017",
                medium = "",
                dimensions = "",
                imageUrl = "$THUMBS/$LOFOTEN/3840px-$LOFOTEN",
                thumbnailUrl = "$THUMBS/$LOFOTEN/500px-$LOFOTEN",
                previewUrl = "$THUMBS/$LOFOTEN/1280px-$LOFOTEN",
                objectUrl = "https://commons.wikimedia.org/wiki/61797653",
                license = CC0,
                width = 5059,
                height = 3373,
            ),
            found(page(61797653)).single(),
        )
    }

    @Test
    fun aSearchIsCleanedNarrowedAndSentAsItself() = runTest {
        val source = FakeSource(answer(page(1)))

        photographs(source).works("""costa "rica" (NOT) -birds incategory:X""")

        val parameters = source.request.url.parameters
        val search = parameters["gsrsearch"].orEmpty()
        assertTrue(search.startsWith("costa rica birds incategory X incategory:\"Images from Unsplash|"), search)
        assertTrue(search.endsWith("filew:>3840 fileh:>2160 haslicense:unrestricted"), search)
        assertEquals("relevance", parameters["gsrsort"])
        assertEquals(galleryUserAgentFor("commons.wikimedia.org"), source.request.headers[HttpHeaders.UserAgent])
    }

    @Test
    fun aQueryWithoutWordsAsksNothing() = runTest {
        val source = FakeSource(answer(page(1)))

        assertEquals(emptyList(), photographs(source).works("\"\" ( OR )"))
        assertEquals(0, source.requests.size)
    }

    @Test
    fun resultsStandInTheSearchsOrderWithWideOnesFirst() = runTest {
        val works = found(page(3, index = 3), page(2, index = 2, size = 3900 to 5200), page(1, index = 1))

        assertEquals(listOf("1", "3", "2"), works.map { it.id })
    }

    @Test
    fun onlyFilesThatAskForNothingAndAreWideEnoughAreKept() = runTest {
        val works = found(
            page(1, license = "pd"),
            page(2, license = "cc-by-sa-4.0"),
            page(3, license = null),
            page(4, size = 3840 to 2560),
            page(5, thumb = "$THUMBS/$LOFOTEN/330px-$LOFOTEN"),
            page(6, title = "File:Winter - Google Art Project-x0-y1.jpg"),
        )

        assertEquals(listOf("1" to PUBLIC_DOMAIN), works.map { it.id to it.license })
    }

    @Test
    fun nothingFoundIsAnAnswerWithoutPages() = runTest {
        val source = FakeSource("""{"batchcomplete":true,"query":{"searchinfo":{"totalhits":0}}}""")

        assertEquals(ArtPage(emptyList(), hasMore = false), photographs(source).pageOf("zzqxjvk"))
    }

    @Test
    fun aPageIsOneRequestAndTheNextOneStartsFiftyFurther() = runTest {
        val source = FakeSource { request ->
            val offset = request.url.parameters["gsroffset"].orEmpty().toInt()
            json(answer(*Array(8) { page(100L + offset + it, index = it) }, rest = if (offset == 0) NEXT else ""))
        }
        val client = photographs(source)

        assertEquals(true, client.pageOf("norway").hasMore)
        assertEquals(1, source.requests.size)
        assertEquals("150", client.works("norway", page = 1).first().id)
        assertEquals(false, client.pageOf("norway", page = 1).hasMore)
        assertEquals(2, source.requests.size)
    }

    @Test
    fun moreAboutTheSamePagesIsNotAnotherPage() = runTest {
        val rest = ""","continue":{"iistart":"2012-10-01T15:04:54Z","continue":"||"}"""

        assertEquals(false, photographs(FakeSource(answer(page(1), rest = rest))).pageOf("norway").hasMore)
    }

    @Test
    fun theChosenPicturesComeInTheirOrderAndUnderTheirOwnTitles() = runTest {
        val clover = page(698773, license = "pd")
        val source = FakeSource(answer(page(42042307), clover, page(80836760)))

        val page = CommonsClient(source.http, CommonsScope.Maps).pageOf()

        assertEquals(listOf("80836760", "698773", "42042307"), page.artworks.map { it.id })
        assertEquals("The world as a clover leaf", page.artworks[1].title)
        assertEquals(false, page.hasMore)
        assertEquals("80836760", source.request.url.parameters["pageids"]?.substringBefore('|'))
    }

    @Test
    fun afterTheChosenOnesASearchGoesOnWithPicturesThatFitTheTv() = runTest {
        val source = FakeSource { request ->
            val isSearch = request.url.parameters["generator"] == "search"
            val chosen = Array(20) { page(CommonsScope.Photographs.chosen.keys.elementAt(it)) }
            json(if (isSearch) answer(page(7), page(8, size = 9000 to 4000)) else answer(*chosen))
        }
        val client = photographs(source)

        assertEquals(true, client.pageOf().hasMore)
        assertEquals(listOf("7"), client.works(page = 1).map { it.id })
    }

    @Test
    fun noScopeAsksForMoreThanFiftyChosenPages() {
        listOf(CommonsScope.Photographs, CommonsScope.Paintings, CommonsScope.Maps).forEach {
            assertTrue(it.chosen.size in 10..50, "${it.source}: ${it.chosen.size}")
        }
    }

    @Test
    fun beingAskedTooOftenIsSaid() = runTest {
        assertEquals(GalleryError.Busy, photographs(FakeSource("{}", HttpStatusCode.TooManyRequests)).failure("norway"))
        assertEquals(GalleryError.Server, photographs(FakeSource("""{"error":{"code":"maxlag"}}""")).failure("norway"))
    }
}
