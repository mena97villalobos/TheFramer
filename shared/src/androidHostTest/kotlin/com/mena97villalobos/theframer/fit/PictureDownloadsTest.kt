package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.PictureProblem
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val PICTURE_BYTES = 900_000
private const val PICTURE_MARK: Byte = 0x4A

/** Answers every request on this machine with what [answer] writes, then closes the connection. */
private class RawServer(private val answer: (OutputStream) -> Unit) : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val requests = AtomicInteger()
    val url = "http://127.0.0.1:${socket.localPort}/original.jpg"

    init {
        thread(isDaemon = true) {
            while (true) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { client.use(::serve) }
            }
        }
    }

    private fun serve(client: Socket) {
        val request = client.getInputStream().bufferedReader()
        do {
            val line = request.readLine()
        } while (!line.isNullOrEmpty())
        requests.incrementAndGet()
        try {
            answer(client.getOutputStream())
        } catch (_: IOException) {
            // The client hung up in the middle, as the cancel test wants.
        }
    }

    override fun close() = socket.close()
}

private fun OutputStream.head(vararg lines: String, status: String = "200 OK") {
    val head = listOf("HTTP/1.1 $status", "Connection: close") + lines
    write(head.joinToString(separator = "\r\n", postfix = "\r\n\r\n").toByteArray())
    flush()
}

class PictureDownloadsTest {
    private val picture = ByteArray(PICTURE_BYTES) { PICTURE_MARK }
    private val dir: File = createTempDirectory("downloads").toFile()

    /** Like the app's own client for pictures, which waits longer for a silent server. */
    private val http = HttpClient(OkHttp) { install(HttpTimeout) { socketTimeoutMillis = 500 } }

    private val downloads = PictureDownloads(dir, http, opens = ::startsLikeAPicture)

    /** Like the phone's own check, this reads the start of the file only, so it accepts half a picture. */
    private fun startsLikeAPicture(file: File): Boolean =
        file.isFile && file.inputStream().use { it.read() } == PICTURE_MARK.toInt()

    @AfterTest
    fun cleanUp() {
        http.close()
        dir.deleteRecursively()
    }

    private fun failureOf(server: RawServer): PictureProblem =
        assertFailsWith<PictureProblem> { runBlocking(Dispatchers.IO) { downloads.fetch(server.url) } }

    private fun assertNothingKept() = assertEquals(emptyList(), dir.list().orEmpty().toList())

    @Test
    fun aWholePictureIsKeptAndDownloadedOnce() = runBlocking(Dispatchers.IO) {
        val server = RawServer { out ->
            out.head("Content-Type: image/jpeg", "Content-Length: $PICTURE_BYTES")
            out.write(picture)
        }
        server.use {
            val shares = mutableListOf<Float>()
            val file = downloads.fetch(server.url) { shares += it }
            assertContentEquals(picture, file.readBytes())
            assertEquals(1f, shares.last())
            assertEquals(shares.sorted(), shares)
            assertEquals(file, downloads.fetch(server.url))
            assertEquals(1, server.requests.get())
            assertEquals(listOf(file.name), dir.list().orEmpty().toList())
        }
    }

    @Test
    fun aPictureCutOffOnTheWayIsNotKept() {
        // A race inside the HTTP client decides whether the loss shows as an exception or as a normal end: try both.
        RawServer { out ->
            out.head("Content-Type: image/jpeg", "Content-Length: $PICTURE_BYTES")
            out.write(picture, 0, PICTURE_BYTES / 3)
        }.use { server ->
            repeat(20) { assertEquals("The download was cut off. Try again.", failureOf(server).message) }
            assertNothingKept()
        }
    }

    @Test
    fun aPictureSentInPiecesAndCutOffIsNotKept() {
        RawServer { out ->
            out.head("Content-Type: image/jpeg", "Transfer-Encoding: chunked")
            out.write("${(PICTURE_BYTES / 3).toString(16)}\r\n".toByteArray())
            out.write(picture, 0, PICTURE_BYTES / 3)
            out.write("\r\n".toByteArray())
        }.use { server ->
            repeat(20) { assertEquals("The download was cut off. Try again.", failureOf(server).message) }
            assertNothingKept()
        }
    }

    @Test
    fun aDownloadThatDoesNotStopIsGivenUp() {
        val small = PictureDownloads(dir, http, maxBytes = PICTURE_BYTES / 2L, opens = ::startsLikeAPicture)
        RawServer { out ->
            out.head("Content-Type: image/jpeg")
            out.write(picture)
        }.use { server ->
            val problem = assertFailsWith<PictureProblem> { runBlocking(Dispatchers.IO) { small.fetch(server.url) } }
            assertEquals("This picture is too large for the phone to open.", problem.message)
            assertNothingKept()
        }
    }

    @Test
    fun aServerThatFallsSilentIsGivenUp() {
        val done = CountDownLatch(1)
        RawServer { out ->
            out.head("Content-Type: image/jpeg", "Content-Length: $PICTURE_BYTES")
            out.write(picture, 0, PICTURE_BYTES / 3)
            out.flush()
            done.await(20, TimeUnit.SECONDS)
        }.use { server ->
            assertEquals("The download was cut off. Try again.", failureOf(server).message)
            done.countDown()
            assertNothingKept()
        }
    }

    @Test
    fun aWebPageInThePicturesPlaceIsNotKept() {
        val page = "<html><body>Checking your browser</body></html>".toByteArray()
        RawServer { out ->
            out.head("Content-Type: text/html", "Content-Length: ${page.size}")
            out.write(page)
        }.use { server ->
            assertEquals("This file is not a picture the phone can open.", failureOf(server).message)
            assertNothingKept()
        }
    }

    @Test
    fun aRefusalNamesNoCode() {
        RawServer { out -> out.head("Content-Length: 0", status = "403 Forbidden") }.use { server ->
            val expected = "The museum did not send the picture. Try again in a moment."
            assertEquals(expected, failureOf(server).message)
        }
    }

    @Test
    fun noConnectionSaysSo() {
        val gone = RawServer {}.apply { close() }
        val expected = "The picture could not be downloaded. Check the connection and try again."
        assertEquals(expected, failureOf(gone).message)
    }

    @Test
    fun aKeptFileThatDoesNotOpenIsDownloadedAgain() = runBlocking(Dispatchers.IO) {
        val server = RawServer { out ->
            out.head("Content-Length: $PICTURE_BYTES")
            out.write(picture)
        }
        server.use {
            val file = downloads.fetch(server.url)
            file.writeText("not a picture any more")
            assertContentEquals(picture, downloads.fetch(server.url).readBytes())
            downloads.discard(server.url)
            assertTrue(downloads.fetch(server.url).isFile)
            assertEquals(3, server.requests.get())
        }
    }

    @Test
    fun twoWhoWantTheSamePictureShareOneDownload() = runBlocking(Dispatchers.IO) {
        val server = RawServer { out ->
            out.head("Content-Length: $PICTURE_BYTES")
            out.write(picture)
        }
        server.use {
            val files = List(4) { async { downloads.fetch(server.url) } }.awaitAll()
            assertEquals(1, files.distinct().size)
            assertEquals(1, server.requests.get())
        }
    }

    @Test
    fun aCancelledDownloadLeavesNothing() = runBlocking(Dispatchers.IO) {
        val started = CountDownLatch(1)
        val done = CountDownLatch(1)
        val server = RawServer { out ->
            out.head("Content-Length: $PICTURE_BYTES")
            out.write(picture, 0, PICTURE_BYTES / 3)
            out.flush()
            started.countDown()
            done.await(20, TimeUnit.SECONDS)
        }
        server.use {
            val job = launch(start = CoroutineStart.UNDISPATCHED) { downloads.fetch(server.url) }
            started.await(20, TimeUnit.SECONDS)
            job.cancelAndJoin()
            done.countDown()
            assertTrue(job.isCancelled)
            assertNothingKept()
        }
    }
}
