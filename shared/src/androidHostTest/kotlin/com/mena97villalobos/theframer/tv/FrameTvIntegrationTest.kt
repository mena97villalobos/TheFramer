package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.D2dSender
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.SelectOutcome
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import com.mena97villalobos.theframer.tv.protocol.UploadProgress
import com.mena97villalobos.theframer.tv.protocol.apiVersion
import com.mena97villalobos.theframer.tv.protocol.artModeStatus
import com.mena97villalobos.theframer.tv.protocol.d2dHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Drives the real client (OkHttp engine, ktor-network D2D socket) against the fake Frame on 127.0.0.1. */
class FrameTvIntegrationTest {
    private val timeouts = FrameTvTimeouts(
        pairingMillis = 3_000,
        openMillis = 3_000,
        requestMillis = 3_000,
        readyToUseMillis = 3_000,
        imageAddedMillis = 5_000,
        preSocketDelayMillis = 50,
        selectMillis = 1_500,
    )
    private lateinit var tv: FakeFrameTv
    private lateinit var client: FrameTvClient
    private lateinit var endpoint: TvEndpoint

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv().start()
        client = FrameTvClient(createTvHttpClient(), createD2dSender(), timeouts)
        endpoint = TvEndpoint("127.0.0.1", tls = false, wsPort = tv.wsPort, restPort = tv.httpPort)
    }

    @AfterTest
    fun tearDown() {
        tv.close()
    }

    @Test
    fun firstPairingIssuesAStringTokenUnderOurName() = runBlocking {
        val token = client.pair(endpoint, storedToken = null)
        assertEquals("10722746", token)
        assertEquals(listOf("VGhlRnJhbWVy"), tv.pairingNames)
    }

    @Test
    fun pairingAcceptsAnIntegerToken() = runBlocking {
        tv.behaviour = tv.behaviour.copy(tokenAsInt = true)
        assertEquals("10722746", client.pair(endpoint, storedToken = null))
    }

    @Test
    fun reconnectingWithAStoredTokenKeepsIt() = runBlocking {
        tv.acceptToken("555")
        assertEquals("555", client.pair(endpoint, storedToken = "555"))
    }

    @Test
    fun aReconnectNeverTakesAnotherDevicesToken() = runBlocking {
        tv.acceptToken("555")
        tv.behaviour = tv.behaviour.copy(strangerToken = "999")
        assertEquals("555", client.pair(endpoint, storedToken = "555"))
    }

    @Test
    fun pairingThatTimesOutOnTheTvFails() = runBlocking {
        tv.behaviour = tv.behaviour.copy(pairing = FakeFrameTv.Pairing.TimeOut)
        assertFailsWith<FrameTvException.PairingTimedOut> { client.pair(endpoint, storedToken = null) }
        Unit
    }

    @Test
    fun pairingDeniedOnTheTvFails() = runBlocking {
        tv.behaviour = tv.behaviour.copy(pairing = FakeFrameTv.Pairing.Unauthorized)
        assertFailsWith<FrameTvException.PairingDenied> { client.pair(endpoint, storedToken = null) }
        Unit
    }

    @Test
    fun artChannelWithoutATokenIsRejected() = runBlocking {
        assertFailsWith<FrameTvException.TokenRejected> { client.openArt(endpoint, token = null) }
        assertFailsWith<FrameTvException.TokenRejected> { client.openArt(endpoint, token = "wrong") }
        Unit
    }

    @Test
    fun deviceInfoComesFromRest() = runBlocking {
        val info = client.deviceInfo(endpoint)
        assertEquals("Fake Frame", info.name)
        assertEquals("25_PTM_FTV", info.model)
        assertTrue(info.frameTvSupport)
        assertTrue(info.tokenAuthSupport)
    }

    @Test
    fun statusRequestsAreAnswered() = runBlocking {
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        try {
            assertEquals("5.0.0.0", art.apiVersion())
            assertEquals("on", art.artModeStatus())
            val versionRequest = tv.artRequests.first()
            assertEquals("api_version", versionRequest["request"]?.jsonPrimitive?.content)
            assertEquals(versionRequest["id"], versionRequest["request_id"])
        } finally {
            art.close()
        }
    }

    @Test
    fun unknownRequestIsNeverAnsweredAndTimesOut() = runBlocking {
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        try {
            assertNull(art.request("get_something_new", timeoutMillis = 500))
        } finally {
            art.close()
        }
    }

    @Test
    fun pairUploadAndSelectEndToEnd() = runBlocking {
        val token = client.pair(endpoint, storedToken = null)
        val art = client.openArt(endpoint, token)
        val jpeg = smallJpeg()
        val progress = mutableListOf<UploadProgress>()
        try {
            val contentId = art.upload(jpeg, "2026:12:19 12:00:00") { progress += it }
            assertEquals("MY_F0049", contentId)
            assertContentEquals(jpeg, tv.uploads.single().bytes)
            assertEquals("jpg", tv.uploads.single().fileType)
            assertEquals(UploadProgress.Requesting, progress.first())
            assertEquals(UploadProgress.Confirming, progress.last())
            val lastTransfer = progress.filterIsInstance<UploadProgress.Transferring>().last()
            assertEquals(jpeg.size.toLong(), lastTransfer.sent)
            assertSendImageRequest(tv.artRequests.single { it.request() == "send_image" }, jpeg.size.toLong())

            assertEquals(SelectOutcome.SentNotConfirmed, art.select(contentId))
            assertEquals(listOf(contentId), tv.selected)
            val select = tv.artRequests.single { it.request() == "select_image" }
            assertEquals(JsonNull, select["category_id"])
            assertEquals("true", select["show"]?.jsonPrimitive?.content)
            assertEquals(select["id"], select["request_id"])
        } finally {
            art.close()
        }
    }

    @Test
    fun uploadCompletesOnAnIdlessImageAddedAlone() = runBlocking {
        tv.behaviour = tv.behaviour.copy(sendImageReply = false)
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        try {
            assertEquals("MY_F0049", art.upload(smallJpeg(), "2026:12:19 12:00:00") {})
        } finally {
            art.close()
        }
    }

    @Test
    fun securedUploadGoesOverTlsWithASelfSignedCertificate() = runBlocking {
        tv.behaviour = tv.behaviour.copy(securedUpload = true)
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        val jpeg = smallJpeg()
        try {
            assertEquals("MY_F0049", art.upload(jpeg, "2026:12:19 12:00:00") {})
            assertContentEquals(jpeg, tv.uploads.single().bytes)
        } finally {
            art.close()
        }
    }

    @Test
    fun selectAnsweredByTheTvIsConfirmed() = runBlocking {
        tv.behaviour = tv.behaviour.copy(answerSelect = true)
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        try {
            assertEquals(SelectOutcome.Confirmed, art.select("MY_F0001"))
        } finally {
            art.close()
        }
    }

    @Test
    fun wrongUploadKeyIsAnErrorFromTheTv() = runBlocking {
        val tampered = D2dSender { connection, _, body, progress ->
            createD2dSender().send(connection, d2dHeader(body.size.toLong(), "badkey00"), body, progress)
        }
        val art = FrameTvClient(createTvHttpClient(), tampered, timeouts).openArt(endpoint, client.pair(endpoint, null))
        try {
            val error = assertFailsWith<FrameTvException.TvError> { art.upload(smallJpeg(), "") {} }
            assertEquals("-1", error.code)
            assertTrue(tv.uploads.isEmpty())
        } finally {
            art.close()
        }
    }

    @Test
    fun wrongUploadLengthIsAnErrorFromTheTv() = runBlocking {
        val tampered = D2dSender { connection, header, body, progress ->
            createD2dSender().send(connection, header, body.copyOf(body.size - 10), progress)
        }
        val art = FrameTvClient(createTvHttpClient(), tampered, timeouts).openArt(endpoint, client.pair(endpoint, null))
        try {
            val error = assertFailsWith<FrameTvException.TvError> { art.upload(smallJpeg(), "") {} }
            assertEquals("-1", error.code)
        } finally {
            art.close()
        }
    }

    @Test
    fun aRefusalDuringTheTransferIsTheTvsErrorNotABrokenTransfer() = runBlocking {
        tv.behaviour = tv.behaviour.copy(refuseTransfer = "-11")
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        try {
            // Large enough that the TV hangs up long before the last byte.
            val error = assertFailsWith<FrameTvException.TvError> { art.upload(ByteArray(24 * 1024 * 1024), "") {} }
            assertEquals("-11", error.code)
        } finally {
            art.close()
        }
    }

    @Test
    fun theNetworkFailingWhileWaitingForAllowIsADroppedConnection() = runBlocking {
        tv.behaviour = tv.behaviour.copy(pairingDelayMillis = 60_000)
        val pairing = async(Dispatchers.IO) { runCatching { client.pair(endpoint, storedToken = null) } }
        withTimeout(5_000) { while (tv.pairingNames.isEmpty()) delay(20) }
        tv.close()
        assertIs<FrameTvException.ConnectionLost>(pairing.await().exceptionOrNull())
        Unit
    }

    @Test
    fun theEndOfAChannelIsNoticedWithoutARequest() = runBlocking {
        val art = client.openArt(endpoint, client.pair(endpoint, null))
        tv.dropArtChannels()
        withTimeout(5_000) { art.awaitEnd() }
        assertFailsWith<FrameTvException.ConnectionLost> { art.artModeStatus() }
        Unit
    }

    @Test
    fun aClosedPortIsUnreachable() = runBlocking {
        val closedPort = ServerSocket(0).use { it.localPort }
        val nowhere = TvEndpoint("127.0.0.1", tls = false, wsPort = closedPort, restPort = closedPort)
        assertIs<FrameTvException.Unreachable>(runCatching { client.pair(nowhere, null) }.exceptionOrNull())
        assertIs<FrameTvException.Unreachable>(runCatching { client.deviceInfo(nowhere) }.exceptionOrNull())
        Unit
    }

    private fun JsonObject.request(): String? = this["request"]?.jsonPrimitive?.content

    private fun assertSendImageRequest(request: JsonObject, size: Long) {
        assertEquals(request["id"], request["request_id"])
        assertEquals("jpg", request["file_type"]?.jsonPrimitive?.content)
        assertEquals(size, request["file_size"]?.jsonPrimitive?.long)
        assertEquals("none", request["matte_id"]?.jsonPrimitive?.content)
        assertEquals("2026:12:19 12:00:00", request["image_date"]?.jsonPrimitive?.content)
        val connInfo = assertIs<JsonObject>(request["conn_info"])
        assertEquals("socket", connInfo["d2d_mode"]?.jsonPrimitive?.content)
        assertEquals(request["id"], connInfo["id"])
        assertTrue(connInfo["connection_id"]!!.jsonPrimitive.long in 0 until (1L shl 32))
    }

    private fun smallJpeg(): ByteArray {
        val image = BufferedImage(160, 90, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 160) for (y in 0 until 90) image.setRGB(x, y, (x * 1_000 + y * 7) and 0xFFFFFF)
        return ByteArrayOutputStream().use { out ->
            check(ImageIO.write(image, "jpg", out))
            out.toByteArray()
        }
    }
}
