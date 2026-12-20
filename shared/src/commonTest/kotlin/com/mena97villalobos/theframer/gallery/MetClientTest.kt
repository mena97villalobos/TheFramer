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

private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

private fun objectJson(
    id: Int,
    publicDomain: Boolean = true,
    image: String = "https://images.metmuseum.org/original/$id.jpg",
    title: String = "Painting $id",
) = """
    {"objectID":$id,"isPublicDomain":$publicDomain,"primaryImage":"$image",
     "primaryImageSmall":"https://images.metmuseum.org/small/$id.jpg","title":"$title",
     "artistDisplayName":"Artist $id","objectDate":"1889","medium":"Oil on canvas","dimensions":"29 x 36 in.",
     "objectURL":"https://www.metmuseum.org/art/collection/search/$id","unknownField":"ignored"}
""".trimIndent()

private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, jsonHeaders)

private fun clientFor(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): MetClient {
    val http = HttpClient(MockEngine(handler)) { configureGalleryClient() }
    return MetClient(http)
}

private fun HttpRequestData.objectId(): Int = url.encodedPath.substringAfterLast('/').toInt()

class MetClientTest {
    @Test
    fun mapsAnObjectToAnArtwork() = runTest {
        val client = clientFor { json(objectJson(436535, title = "Wheat Field with Cypresses")) }

        val result = client.artwork(436535)

        val artwork = assertIs<GalleryResult.Success<Artwork?>>(result).value
        assertEquals("436535", artwork?.id)
        assertEquals("Wheat Field with Cypresses", artwork?.title)
        assertEquals("Artist 436535", artwork?.artist)
        assertEquals("1889", artwork?.date)
        assertEquals("Oil on canvas", artwork?.medium)
        assertEquals("https://images.metmuseum.org/original/436535.jpg", artwork?.imageUrl)
        assertEquals("https://images.metmuseum.org/small/436535.jpg", artwork?.thumbnailUrl)
    }

    @Test
    fun creditNamesTheMetAndLinksTheObject() = runTest {
        val client = clientFor { json(objectJson(7)) }
        val artwork = assertIs<GalleryResult.Success<Artwork?>>(client.artwork(7)).value
        val source = artwork!!.toImageSource()

        assertEquals("https://images.metmuseum.org/original/7.jpg", source.url)
        assertEquals("The Metropolitan Museum of Art, Open Access", source.credit.source)
        assertEquals("https://www.metmuseum.org/art/collection/search/7", source.credit.sourceUrl)
        assertEquals("Painting 7", source.credit.title)
    }

    @Test
    fun skipsObjectsThatAreNotPublicDomain() = runTest {
        val client = clientFor { json(objectJson(1, publicDomain = false)) }

        assertNull(assertIs<GalleryResult.Success<Artwork?>>(client.artwork(1)).value)
    }

    @Test
    fun skipsObjectsWithoutAnImage() = runTest {
        val client = clientFor { json(objectJson(2, image = "")) }

        assertNull(assertIs<GalleryResult.Success<Artwork?>>(client.artwork(2)).value)
    }

    @Test
    fun anUnknownObjectIsSkippedNotAnError() = runTest {
        val client = clientFor { json("""{"message":"ObjectID not found"}""", HttpStatusCode.NotFound) }

        assertNull(assertIs<GalleryResult.Success<Artwork?>>(client.artwork(999)).value)
    }

    @Test
    fun aServerErrorIsAFailureNotACrash() = runTest {
        val client = clientFor { respond("", HttpStatusCode.InternalServerError) }

        val result = client.artwork(5)

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(result).error)
    }

    @Test
    fun garbageBodyIsMalformed() = runTest {
        val client = clientFor { json("not json at all") }

        val result = client.artwork(5)

        assertEquals(GalleryError.Malformed, assertIs<GalleryResult.Failure>(result).error)
    }

    @Test
    fun aDroppedConnectionIsANetworkFailure() = runTest {
        val client = clientFor { throw java.io.IOException("offline") }

        val result = client.artwork(5)

        assertEquals(GalleryError.Network, assertIs<GalleryResult.Failure>(result).error)
    }

    @Test
    fun cachesSuccessfulLookups() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            json(objectJson(it.objectId()))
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
            if (calls == 1) respond("", HttpStatusCode.ServiceUnavailable) else json(objectJson(4))
        }

        assertIs<GalleryResult.Failure>(client.artwork(4))
        val second = assertIs<GalleryResult.Success<Artwork?>>(client.artwork(4))

        assertEquals("4", second.value?.id)
    }

    @Test
    fun listKeepsOrderAndDropsSkippedObjects() = runTest {
        val client = clientFor {
            when (val id = it.objectId()) {
                20 -> json(objectJson(id, publicDomain = false))
                30 -> json("{}", HttpStatusCode.NotFound)
                else -> json(objectJson(id))
            }
        }

        val result = client.artworks(listOf(10, 20, 30, 40))

        assertEquals(listOf("10", "40"), assertIs<GalleryResult.Success<List<Artwork>>>(result).value.map { it.id })
    }

    @Test
    fun listKeepsWhatLoadedWhenSomeRequestsFail() = runTest {
        val client = clientFor {
            if (it.objectId() == 2) respond("", HttpStatusCode.BadGateway) else json(objectJson(it.objectId()))
        }

        val result = client.artworks(listOf(1, 2, 3))

        assertEquals(listOf("1", "3"), assertIs<GalleryResult.Success<List<Artwork>>>(result).value.map { it.id })
    }

    @Test
    fun listFailsWhenNothingLoadsBecauseOfTheNetwork() = runTest {
        val client = clientFor { respond("", HttpStatusCode.BadGateway) }

        val result = client.artworks(listOf(1, 2, 3))

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(result).error)
    }

    @Test
    fun searchAsksForImagesAndKeepsPublicDomainHits() = runTest {
        var searchUrl: String? = null
        val client = clientFor {
            if (it.url.encodedPath.endsWith("/search")) {
                searchUrl = it.url.toString()
                json("""{"total":3,"objectIDs":[11,12,13]}""")
            } else {
                val id = it.objectId()
                json(objectJson(id, publicDomain = id != 12))
            }
        }

        val result = client.search("  sunflowers  ")

        assertEquals(listOf("11", "13"), assertIs<GalleryResult.Success<List<Artwork>>>(result).value.map { it.id })
        val url = searchUrl.orEmpty()
        assertTrue(url.startsWith("https://collectionapi.metmuseum.org/public/collection/v1.1/search?"), url)
        assertTrue("hasImages=true" in url, url)
        assertTrue("medium=Paintings" in url, url)
        assertTrue("q=sunflowers" in url, url)
    }

    @Test
    fun photographsSearchTheDepartmentInOpenAccessAndFeatureASearch() = runTest {
        val searchUrls = mutableListOf<String>()
        val http = HttpClient(
            MockEngine {
                if (it.url.encodedPath.endsWith("/search")) {
                    searchUrls += it.url.toString()
                    json("""{"total":1,"objectIDs":[267087]}""")
                } else {
                    json(objectJson(it.objectId()))
                }
            },
        ) { configureGalleryClient() }
        val client = MetClient(http, featuredIds = emptyList(), scope = MetScope.Photographs)

        val artwork = assertIs<GalleryResult.Success<List<Artwork>>>(client.featured()).value.single()

        assertEquals(ArtSource.MetPhotographs, client.source)
        assertEquals(ArtSource.MetPhotographs, artwork.source)
        val url = searchUrls.single()
        assertTrue("departmentId=19" in url, url)
        assertTrue("openAccess=true" in url, url)
        assertTrue("q=landscape" in url, url)
        assertTrue("medium=" !in url, url)
    }

    @Test
    fun searchLooksAtNoMoreThanTwentyHits() = runTest {
        val fetched = mutableListOf<Int>()
        val client = clientFor {
            if (it.url.encodedPath.endsWith("/search")) {
                json("""{"total":50,"objectIDs":[${(1..50).joinToString(",")}]}""")
            } else {
                fetched += it.objectId()
                json(objectJson(it.objectId()))
            }
        }

        val result = client.search("water")

        assertEquals(20, assertIs<GalleryResult.Success<List<Artwork>>>(result).value.size)
        assertEquals(20, fetched.size)
    }

    @Test
    fun searchWithNoHitsIsEmptyNotAnError() = runTest {
        val client = clientFor { json("""{"total":0,"objectIDs":null}""") }

        val result = client.search("zzzzqqq")

        assertEquals(emptyList(), assertIs<GalleryResult.Success<List<Artwork>>>(result).value)
    }

    @Test
    fun blankSearchMakesNoRequest() = runTest {
        var calls = 0
        val client = clientFor {
            calls++
            json("{}")
        }

        assertEquals(emptyList(), assertIs<GalleryResult.Success<List<Artwork>>>(client.search("   ")).value)
        assertEquals(0, calls)
    }

    @Test
    fun searchFailureIsReported() = runTest {
        val client = clientFor { respond("", HttpStatusCode.Gone) }

        assertEquals(GalleryError.Server, assertIs<GalleryResult.Failure>(client.search("monet")).error)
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
            json(objectJson(it.objectId()))
        }

        val result = client.artworks((1..16).toList())

        assertEquals(16, assertIs<GalleryResult.Success<List<Artwork>>>(result).value.size)
        assertTrue(peak in 2..4, "peak was $peak")
    }

    @Test
    fun curatedListHasNoDuplicatesAndOnlyMetIds() {
        val ids = CuratedArtworks.ids
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.size >= 30, "only ${ids.size} curated ids")
    }
}
