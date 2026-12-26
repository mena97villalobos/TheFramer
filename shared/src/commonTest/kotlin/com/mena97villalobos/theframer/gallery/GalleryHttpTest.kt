package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Serializable
private data class Record(val name: String = "", val width: Int = 0)

@Serializable
private data class Answer(@Serializable(with = ReadableRecords::class) val records: List<Record> = emptyList())

private const val URL = "https://museum.test/search"

private suspend fun FakeSource.records(): GalleryResult<List<Record>> =
    guardedGallery { http.getJson<Answer>(URL).records }

class GalleryHttpTest {
    @Test
    fun aRefusalIsNotTheSameAsABrokenServer() = runTest {
        val errors = listOf(403, 429, 404, 500).associateWith { FakeSource("", HttpStatusCode.fromValue(it)).records() }

        assertEquals(
            mapOf(
                403 to GalleryResult.Failure(GalleryError.Busy),
                429 to GalleryResult.Failure(GalleryError.Busy),
                404 to GalleryResult.Failure(GalleryError.Server),
                500 to GalleryResult.Failure(GalleryError.Server),
            ),
            errors,
        )
    }

    @Test
    fun onlyHttpsAddressesAreAsked() = runTest {
        var asked = 0
        val engine = MockEngine {
            asked++
            respond("{}")
        }
        listOf(HttpClient(engine) { configureGalleryClient() }, HttpClient(engine) { configureImageClient() }).forEach {
            assertFailsWith<GalleryFailure> { it.get("http://192.168.1.1/reboot") }
        }
        assertEquals(0, asked)
    }

    @Test
    fun jsonIsReadWhateverItIsCalled() = runTest {
        val plain = FakeSource {
            respond("""{"records":[{"name":"a"}]}""", headers = headersOf(HttpHeaders.ContentType, "text/plain"))
        }

        assertEquals(GalleryResult.Success(listOf(Record("a"))), plain.records())
    }

    @Test
    fun aNullCountsAsNotGiven() = runTest {
        val source = FakeSource("""{"records":[{"name":null,"width":null}]}""")

        assertEquals(GalleryResult.Success(listOf(Record())), source.records())
    }

    @Test
    fun oneOddRecordDoesNotCostTheOthers() = runTest {
        val source = FakeSource(
            """{"records":[{"name":"a"},{"name":["b"]},7,{"name":"c","width":"wide"},{"name":"d"}]}""",
        )

        assertEquals(GalleryResult.Success(listOf(Record("a"), Record("d"))), source.records())
    }

    @Test
    fun recordsThatAreAllOddAreNotNothingFound() = runTest {
        assertEquals(GalleryResult.Failure(GalleryError.Malformed), FakeSource("""{"records":[7,8]}""").records())
        assertEquals(GalleryResult.Failure(GalleryError.Malformed), FakeSource("""{"records":7}""").records())
        assertEquals(GalleryResult.Success(emptyList()), FakeSource("""{"records":[]}""").records())
    }

    @Test
    fun aPageThatIsNoJsonIsMalformedAndALostConnectionIsNot() = runTest {
        val offline = FakeSource { throw java.io.IOException("offline") }

        assertEquals(GalleryResult.Failure(GalleryError.Malformed), FakeSource("<html>").records())
        assertEquals(GalleryResult.Failure(GalleryError.Network), offline.records())
    }

    @Test
    fun aPictureTheServerIsSlowToDrawIsAskedForAgain() = runTest {
        val source = PictureServer { attempt ->
            if (attempt == 1) throw SocketTimeoutException("silent") else respond("picture")
        }

        assertEquals("picture", source.http.get(URL).bodyAsText())
        assertEquals(2, source.requests)
    }

    @Test
    fun aPictureThatIsNotThereIsAskedForOnceAndABrokenServerThreeTimes() = runTest {
        val missing = PictureServer { respond("", HttpStatusCode.NotFound) }
        val broken = PictureServer { respond("", HttpStatusCode.InternalServerError) }

        assertEquals(HttpStatusCode.NotFound, missing.http.get(URL).status)
        assertEquals(HttpStatusCode.InternalServerError, broken.http.get(URL).status)
        assertEquals(1 to 3, missing.requests to broken.requests)
    }

    @Test
    fun withoutAConnectionAPictureFailsAtOnce() = runTest {
        val offline = PictureServer { throw java.io.IOException("offline") }

        assertFailsWith<java.io.IOException> { offline.http.get(URL) }
        assertEquals(1, offline.requests)
    }
}

/** An image server that answers each attempt, counted from 1, as [answer] says. */
private class PictureServer(answer: suspend MockRequestHandleScope.(attempt: Int) -> HttpResponseData) {
    var requests = 0
    val http = HttpClient(MockEngine { answer(++requests) }) { configureImageClient() }
}
