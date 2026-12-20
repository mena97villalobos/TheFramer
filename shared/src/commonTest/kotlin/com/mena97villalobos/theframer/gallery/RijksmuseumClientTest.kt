package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val ldJsonHeaders = headersOf(HttpHeaders.ContentType, "application/ld+json")

private const val PDM = "http://creativecommons.org/publicdomain/mark/1.0/"
private const val IN_COPYRIGHT = "http://rightsstatements.org/vocab/InC/1.0/"
private const val PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel"

/** Trimmed from the live `edm-framed` record of The Milkmaid (200108369) on 2026-12-19. */
private val milkmaidJson = """
    {"@context":"https://www.europeana.eu/schemas/context/edm.jsonld",
     "id":"https://id.rijksmuseum.nl/200108369#aggregation","type":"Aggregation",
     "aggregatedCHO":{
       "id":"https://id.rijksmuseum.nl/200108369","type":"ProvidedCHO",
       "alternative":{"nl":["De keukenmeid","De melkmeid"]},
       "created":[{"@language":"en","@value":"c. 1660"},{"@language":"nl","@value":"ca. 1660"}],
       "creator":[{"id":"https://id.rijksmuseum.nl/2101778","type":"edm:Agent",
         "$PREF_LABEL":[{"@language":"en","@value":"Johannes Vermeer"},
           {"@language":"nl","@value":"Johannes Vermeer"}]}],
       "dcType":[{"id":"https://id.rijksmuseum.nl/2208",
         "$PREF_LABEL":[{"@language":"en","@value":"painting"},{"@language":"nl","@value":"schilderij"}]}],
       "extent":[{"@language":"en","@value":"height 45.5 cm x width 41 cm"},
         {"@language":"nl","@value":"hoogte 45,5 cm x breedte 41 cm"}],
       "identifier":["SK-A-2344"],
       "medium":[
         {"id":"https://id.rijksmuseum.nl/22010",
          "$PREF_LABEL":[{"@language":"en","@value":"canvas"},{"@language":"nl","@value":"doek"}]},
         {"id":"https://id.rijksmuseum.nl/2209",
          "$PREF_LABEL":[{"@language":"en","@value":"oil paint (paint)"},{"@language":"nl","@value":"olieverf"}]}],
       "title":{"en":"The Milkmaid","nl":"Het melkmeisje"}},
     "edmRights":"$PDM",
     "isShownAt":{"id":"https://www.rijksmuseum.nl/nl/collectie/object/SK-A-2344--42dd0e658c2979aec8e144d2357c55c0"},
     "isShownBy":{"id":"https://iiif.micr.io/QkOGy/full/max/0/default.jpg","type":"WebResource"}}
""".trimIndent()

/** A record in the shape the live API gives: a language-map title, one creator, an IIIF image. */
private fun recordJson(
    id: Long,
    rights: String = PDM,
    image: String? = "https://iiif.micr.io/img$id/full/max/0/default.jpg",
    title: String = """{"en":"Painting $id","nl":"Schilderij $id"}""",
    identifier: String? = "SK-A-$id",
): String {
    val identifierField = identifier?.let { """"identifier":"$it",""" }.orEmpty()
    val imageField = image?.let { """"isShownBy":{"id":"$it"},""" }.orEmpty()
    return """
        {"aggregatedCHO":{
           "title":$title,
           "creator":{"id":"https://id.rijksmuseum.nl/1","$PREF_LABEL":{"@language":"en","@value":"Artist $id"}},
           "created":{"@language":"en","@value":"1650"},
           $identifierField
           "unknownField":"ignored"},
         $imageField
         "isShownAt":{"id":"https://www.rijksmuseum.nl/nl/collectie/object/$id"},
         "edmRights":"$rights"}
    """.trimIndent()
}

private fun searchItem(id: Long) = """{"id":"https://id.rijksmuseum.nl/$id","type":"HumanMadeObject"}"""

private fun searchJson(vararg ids: Long) = """
    {"@context":"https://linked.art/ns/v1/search.json","type":"OrderedCollectionPage",
     "partOf":{"type":"OrderedCollection","totalItems":${ids.size}},
     "orderedItems":[${ids.joinToString(",") { searchItem(it) }}]}
""".trimIndent()

private fun MockRequestHandleScope.ldJson(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, ldJsonHeaders)

private fun clientFor(
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
): RijksmuseumClient {
    val http = HttpClient(MockEngine(handler)) { configureGalleryClient() }
    return RijksmuseumClient(http)
}

private fun HttpRequestData.isSearch(): Boolean = url.encodedPath == "/search/collection"

private fun HttpRequestData.objectId(): Long = url.encodedPath.substringAfterLast('/').toLong()

private fun GalleryResult<List<Artwork>>.ids(): List<String> =
    assertIs<GalleryResult.Success<List<Artwork>>>(this).value.map { it.id }

class RijksmuseumClientTest {
    @Test
    fun mapsTheMilkmaidRecordToAnArtwork() = runTest {
        val client = clientFor { ldJson(milkmaidJson) }

        val artwork = assertIs<GalleryResult.Success<Artwork?>>(client.artwork(200108369)).value!!

        assertEquals(ArtSource.Rijksmuseum, artwork.source)
        assertEquals("200108369", artwork.id)
        assertEquals("The Milkmaid", artwork.title)
        assertEquals("Johannes Vermeer", artwork.artist)
        assertEquals("c. 1660", artwork.date)
        assertEquals("canvas, oil paint (paint)", artwork.medium)
        assertEquals("height 45.5 cm x width 41 cm", artwork.dimensions)
        assertEquals("https://iiif.micr.io/QkOGy/full/!3840,3840/0/default.jpg", artwork.imageUrl)
        assertEquals("https://iiif.micr.io/QkOGy/full/!400,800/0/default.jpg", artwork.thumbnailUrl)
        assertEquals("https://www.rijksmuseum.nl/en/collection/SK-A-2344", artwork.objectUrl)
    }

    @Test
    fun asksForTheEdmFramedProfileAsLinkedDataJson() = runTest {
        var request: HttpRequestData? = null
        val client = clientFor {
            request = it
            ldJson(milkmaidJson)
        }

        client.artwork(200108369)

        val sent = request!!
        assertEquals("https://data.rijksmuseum.nl/200108369?_profile=edm-framed", sent.url.toString())
        assertTrue("application/ld+json" in sent.headers[HttpHeaders.Accept].orEmpty(), sent.headers.toString())
    }

    @Test
    fun creditNamesTheRijksmuseumAndLinksTheObject() = runTest {
        val client = clientFor { ldJson(milkmaidJson) }
        val artwork = assertIs<GalleryResult.Success<Artwork?>>(client.artwork(200108369)).value!!
        val source = artwork.toImageSource()

        assertEquals("Rijksmuseum, Amsterdam", source.credit.source)
        assertEquals("https://www.rijksmuseum.nl/en/collection/SK-A-2344", source.credit.sourceUrl)
        assertEquals("The Milkmaid", source.credit.title)
    }

    @Test
    fun fallsBackToTheDutchTitleAndTheShownAtPage() = runTest {
        val client = clientFor {
            ldJson(recordJson(7, title = """{"nl":"Kinderen  van Lingadjati"}""", identifier = null))
        }

        val artwork = assertIs<GalleryResult.Success<Artwork?>>(client.artwork(7)).value!!

        assertEquals("Kinderen van Lingadjati", artwork.title)
        assertEquals("Artist 7", artwork.artist)
        assertEquals("", artwork.medium)
        assertEquals("", artwork.dimensions)
        assertEquals("https://www.rijksmuseum.nl/nl/collectie/object/7", artwork.objectUrl)
    }

    @Test
    fun aNonIiifImageIsUsedAsItIs() = runTest {
        val client = clientFor { ldJson(recordJson(8, image = "https://example.org/painting.jpg")) }

        val artwork = assertIs<GalleryResult.Success<Artwork?>>(client.artwork(8)).value!!

        assertEquals("https://example.org/painting.jpg", artwork.imageUrl)
        assertEquals("https://example.org/painting.jpg", artwork.thumbnailUrl)
    }

    @Test
    fun acceptsCc0Rights() = runTest {
        val client = clientFor { ldJson(recordJson(9, rights = "https://creativecommons.org/publicdomain/zero/1.0/")) }

        assertEquals("9", assertIs<GalleryResult.Success<Artwork?>>(client.artwork(9)).value?.id)
    }

    @Test
    fun skipsAnObjectWithoutAnImage() = runTest {
        val client = clientFor { ldJson(recordJson(1, image = null)) }

        assertNull(assertIs<GalleryResult.Success<Artwork?>>(client.artwork(1)).value)
    }

    @Test
    fun skipsAnInCopyrightPaintingEvenWithAnImage() = runTest {
        val client = clientFor { ldJson(recordJson(2, rights = IN_COPYRIGHT)) }

        assertNull(assertIs<GalleryResult.Success<Artwork?>>(client.artwork(2)).value)
    }

    @Test
    fun anUnknownObjectIsSkippedNotAnError() = runTest {
        val client = clientFor { ldJson("""{"error":"not found"}""", HttpStatusCode.NotFound) }

        assertNull(assertIs<GalleryResult.Success<Artwork?>>(client.artwork(999)).value)
    }

    @Test
    fun aServerErrorIsAFailureNotACrash() = runTest {
        val client = clientFor { respond("", HttpStatusCode.InternalServerError) }

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.artwork(5)).error)
    }

    @Test
    fun garbageBodyIsMalformed() = runTest {
        val client = clientFor { ldJson("not json at all") }

        assertEquals(GalleryError.Malformed, assertIs<GalleryResult.Failure>(client.artwork(5)).error)
    }

    @Test
    fun aDroppedConnectionIsANetworkFailure() = runTest {
        val client = clientFor { throw java.io.IOException("offline") }

        assertEquals(GalleryError.Network, assertIs<GalleryResult.Failure>(client.artwork(5)).error)
    }

    @Test
    fun cachesSuccessfulLookups() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            ldJson(recordJson(it.objectId()))
        }

        client.artwork(3)
        client.artwork(3)
        client.artworks(listOf(3))

        assertEquals(1, calls)
    }

    @Test
    fun doesNotCacheFailures() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            if (calls == 1) respond("", HttpStatusCode.ServiceUnavailable) else ldJson(recordJson(4))
        }

        assertIs<GalleryResult.Failure>(client.artwork(4))

        assertEquals("4", assertIs<GalleryResult.Success<Artwork?>>(client.artwork(4)).value?.id)
    }

    @Test
    fun featuredKeepsOrderAndDropsSkippedObjects() = runTest {
        val http = HttpClient(
            MockEngine {
                when (val id = it.objectId()) {
                    20L -> ldJson(recordJson(id, image = null))
                    30L -> ldJson(recordJson(id, rights = IN_COPYRIGHT))
                    else -> ldJson(recordJson(id))
                }
            },
        ) { configureGalleryClient() }
        val client = RijksmuseumClient(http, featuredIds = listOf(10, 20, 30, 40))

        assertEquals(listOf("10", "40"), client.featured().ids())
    }

    @Test
    fun searchAsksForPaintingsWithImagesByTitleAndByCreator() = runTest {
        val searches = mutableListOf<String>()
        val client = clientFor {
            if (it.isSearch()) {
                searches += it.url.toString()
                ldJson(searchJson())
            } else {
                ldJson(recordJson(it.objectId()))
            }
        }

        client.search("  night watch  ")

        assertEquals(2, searches.size, searches.toString())
        val searchUrl = "https://data.rijksmuseum.nl/search/collection?"
        assertTrue(searches.all { it.startsWith(searchUrl) }, searches.toString())
        assertTrue(searches.all { "type=painting" in it && "imageAvailable=true" in it }, searches.toString())
        assertTrue(searches.any { "title=night+watch" in it || "title=night%20watch" in it }, searches.toString())
        assertTrue(searches.any { "creator=night+watch" in it || "creator=night%20watch" in it }, searches.toString())
    }

    @Test
    fun searchInterleavesTitleAndCreatorHitsWithoutRepeatsAndDropsUnusableOnes() = runTest {
        val client = clientFor {
            when {
                it.isSearch() && it.url.parameters.contains("title") -> ldJson(searchJson(1, 2, 3))
                it.isSearch() -> ldJson(searchJson(2, 4, 5))
                it.objectId() == 3L -> ldJson(recordJson(3, image = null))
                else -> ldJson(recordJson(it.objectId()))
            }
        }

        assertEquals(listOf("1", "2", "4", "5"), client.search("vermeer").ids())
    }

    @Test
    fun searchLooksAtNoMoreThanTwentyHits() = runTest {
        val fetched = mutableListOf<Long>()
        val client = clientFor {
            if (it.isSearch()) {
                val offset = if (it.url.parameters.contains("title")) 0L else 100L
                ldJson(searchJson(*LongArray(50) { index -> offset + index + 1 }))
            } else {
                fetched += it.objectId()
                ldJson(recordJson(it.objectId()))
            }
        }

        assertEquals(20, client.search("landscape").ids().size)
        assertEquals(20, fetched.size)
    }

    @Test
    fun searchKeepsOneSideWhenTheOtherFails() = runTest {
        val client = clientFor {
            when {
                it.isSearch() && it.url.parameters.contains("title") -> respond("", HttpStatusCode.BadGateway)
                it.isSearch() -> ldJson(searchJson(6))
                else -> ldJson(recordJson(it.objectId()))
            }
        }

        assertEquals(listOf("6"), client.search("rembrandt").ids())
    }

    @Test
    fun searchFailsWhenBothSearchesFail() = runTest {
        val client = clientFor { respond("", HttpStatusCode.Gone) }

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.search("monet")).error)
    }

    @Test
    fun malformedSearchIsReported() = runTest {
        val client = clientFor { ldJson("<html>") }

        assertEquals(GalleryError.Malformed, assertIs<GalleryResult.Failure>(client.search("monet")).error)
    }

    @Test
    fun searchWithNoHitsIsEmptyNotAnError() = runTest {
        val client = clientFor { ldJson(searchJson()) }

        assertEquals(emptyList(), client.search("zzzzqqq").ids())
    }

    @Test
    fun blankSearchMakesNoRequest() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            ldJson("{}")
        }

        assertEquals(emptyList(), client.search("   ").ids())
        assertEquals(0, calls)
    }

    @Test
    fun neverMoreThanFourRequestsInFlight() = runTest {
        val counters = Mutex()
        var inFlight = 0
        var peak = 0
        val client = clientFor {
            counters.withLock {
                inFlight++
                peak = maxOf(peak, inFlight)
            }
            delay(20)
            counters.withLock { inFlight-- }
            ldJson(recordJson(it.objectId()))
        }

        assertEquals(16, client.artworks((1L..16L).toList()).ids().size)
        assertTrue(peak in 2..4, "peak was $peak")
    }

    @Test
    fun curatedListHasNoDuplicates() {
        val ids = RijksmuseumCuratedArtworks.ids
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.size >= 20, "only ${ids.size} curated ids")
    }
}
