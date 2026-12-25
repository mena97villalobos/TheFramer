package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** One tap on "Send to TV" from outside the TV screen, against the fake TV. */
class TvLinkTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
    private val image = ExportedImage(path = "/unused.jpg", width = 3840, height = 2160, sizeBytes = 7)
    private lateinit var tv: FakeFrameTv
    private lateinit var scope: CoroutineScope
    private lateinit var platform: TestPlatform
    private lateinit var controller: TvController
    private lateinit var link: TvLink

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv().start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        platform = TestPlatform(jpeg)
        controller = TvController(platform, scope) { host, _ ->
            TvEndpoint(host, tls = false, wsPort = tv.wsPort, restPort = tv.httpPort)
        }
        link = ControllerTvLink(controller, platform, scope)
    }

    @AfterTest
    fun tearDown() {
        runBlocking { controller.close() }
        scope.cancel()
        tv.close()
    }

    private suspend fun awaitEnd(): TvDelivery = withTimeout(AWAIT_MILLIS) {
        link.delivery.first { it is TvDelivery.Done || it is TvDelivery.Failed }
    }

    @Test
    fun connectsToTheKnownTvUploadsAndShows() = runBlocking {
        platform.tokens.last = RememberedTv("127.0.0.1", plain = true)
        link.sendAndShow(image)
        assertIs<TvDelivery.Done>(awaitEnd())
        assertContentEquals(jpeg, tv.uploads.single().bytes)
        assertEquals(listOf("MY_F0049"), tv.selected)
        val status = withTimeout(AWAIT_MILLIS) { link.status.first { it is TvLinkStatus.Ready } }
        assertEquals(TvLinkStatus.Ready("Fake Frame"), status)
    }

    @Test
    fun withoutAKnownTvItSaysToConnectFirst() = runBlocking {
        assertEquals(TvLinkStatus.None, link.status.value)
        link.sendAndShow(image)
        val failed = assertIs<TvDelivery.Failed>(awaitEnd())
        assertTrue("Connect" in failed.message, failed.message)
        assertTrue(tv.uploads.isEmpty())
    }

    @Test
    fun aRefusedPairingIsTheDeliverysFailure() = runBlocking {
        tv.behaviour = tv.behaviour.copy(pairing = FakeFrameTv.Pairing.TimeOut)
        platform.tokens.last = RememberedTv("127.0.0.1", plain = true)
        link.sendAndShow(image)
        val failed = assertIs<TvDelivery.Failed>(awaitEnd())
        assertTrue("Allow" in failed.message, failed.message)
        assertIs<TvLinkStatus.Away>(link.status.value)
        link.dismissDelivery()
        assertEquals(TvDelivery.Idle, link.delivery.value)
    }
}
