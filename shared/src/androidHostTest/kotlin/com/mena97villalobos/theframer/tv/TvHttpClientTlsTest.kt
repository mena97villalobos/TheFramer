package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.selfSignedTlsContext
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The production client trusts the TV's self-signed certificate on an IP address (no CA, no hostname match), which
 * every other test skips because the fake speaks plain ws/http.
 */
class TvHttpClientTlsTest {
    @Test
    fun selfSignedCertificateOnAnIpAddressIsAccepted() = runBlocking {
        val context = checkNotNull(selfSignedTlsContext()) { "keytool is needed for this test" }
        val server = context.serverSocketFactory.createServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val responder = thread {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                while (input.readLine().orEmpty().isNotEmpty()) {
                    // Read the request headers up to the blank line.
                }
                socket.getOutputStream().write(
                    listOf("HTTP/1.1 200 OK", "Content-Length: 2", "Connection: close", "", "ok")
                        .joinToString("\r\n")
                        .toByteArray(),
                )
                socket.getOutputStream().flush()
            }
        }
        val client = createTvHttpClient()
        try {
            assertEquals("ok", client.get("https://127.0.0.1:${server.localPort}/api/v2/").bodyAsText())
        } finally {
            client.close()
            responder.join(5_000)
            server.close()
        }
    }

    @Test
    fun aRedirectIsNotFollowed() = runBlocking {
        val server = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))
        val asked = AtomicInteger()
        val responder = thread(isDaemon = true) {
            while (true) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                socket.use {
                    asked.incrementAndGet()
                    val input = it.getInputStream().bufferedReader()
                    while (input.readLine().orEmpty().isNotEmpty()) {
                        // Read the request headers up to the blank line.
                    }
                    val head = listOf("HTTP/1.1 302 Found", "Location: /elsewhere", "Content-Length: 0", "", "")
                    it.getOutputStream().write(head.joinToString("\r\n").toByteArray())
                }
            }
        }
        val client = createTvHttpClient()
        try {
            assertEquals(302, client.get("http://127.0.0.1:${server.localPort}/api/v2/").status.value)
            assertEquals(1, asked.get())
        } finally {
            client.close()
            server.close()
            responder.join(5_000)
        }
    }
}
