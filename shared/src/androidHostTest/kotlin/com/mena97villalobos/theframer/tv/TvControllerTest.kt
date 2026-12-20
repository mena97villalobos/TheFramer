package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Longest wait for a state: the fake TV answers in milliseconds, a loaded CI runner can take seconds.
private const val AWAIT_MILLIS = 30_000L

/** The screen's state machine against the fake TV, with in-memory storage and no discovery. */
class TvControllerTest {
    private class MemoryTokens : TvTokenStore {
        val tokens = mutableMapOf<String, String>()
        var last: RememberedTv? = null

        override fun token(tvKey: String) = tokens[tvKey]

        override fun saveToken(tvKey: String, token: String) {
            tokens[tvKey] = token
        }

        override fun forget(tvKey: String, host: String) {
            tokens.remove(tvKey)
            if (last?.host == host) last = null
        }

        override fun lastTv() = last

        override fun rememberTv(tv: RememberedTv) {
            last = tv
        }
    }

    private class TestPlatform(val image: ByteArray, override val isDebugBuild: Boolean = true) : TvPlatform {
        override val tokens = MemoryTokens()

        override fun newClient() = FrameTvClient(
            createTvHttpClient(),
            createD2dSender(),
            // Opening and requests get room for a cold JVM on the shared CI runner (one connect timed out there on
            // 2026-12-20); pairing stays short because pairingTimeoutIsAReadableFailure waits it out.
            FrameTvTimeouts(pairingMillis = 3_000, openMillis = 10_000, requestMillis = 10_000, selectMillis = 1_000),
        )

        override suspend fun discoverHosts(): List<String> = emptyList()

        override suspend fun readImage(path: String) = image

        override fun imageDateNow() = "2026:12:19 12:00:00"
    }

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5, 0xFF.toByte(), 0xD9.toByte())
    private val image = ExportedImage(path = "/unused.jpg", width = 3840, height = 2160, sizeBytes = 9)
    private lateinit var tv: FakeFrameTv
    private lateinit var scope: CoroutineScope
    private lateinit var platform: TestPlatform

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv().start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        platform = TestPlatform(jpeg)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        tv.close()
    }

    private fun controller() = TvController(platform, scope) { host, _ ->
        TvEndpoint(host, tls = false, wsPort = tv.wsPort, restPort = tv.httpPort)
    }

    private suspend fun TvController.awaitState(predicate: (TvUiState) -> Boolean): TvUiState =
        withTimeout(AWAIT_MILLIS) { state.first(predicate) }

    /** Waits for Connected; a Failed state fails the test with the app's own message instead of a bare timeout. */
    private suspend fun TvController.awaitConnected(): ConnectionState.Connected {
        val connection = awaitState {
            it.connection is ConnectionState.Connected || it.connection is ConnectionState.Failed
        }.connection
        return assertIs<ConnectionState.Connected>(connection, "connect failed: $connection")
    }

    @Test
    fun connectSendAndShowStoresTheTokenByTvId() = runBlocking {
        val controller = controller()
        controller.onPlainConnection(true)
        controller.connect("127.0.0.1")
        val connected = controller.awaitConnected()
        assertEquals("Fake Frame", connected.info.name)
        assertEquals("5.0.0.0", connected.apiVersion)
        assertEquals("on", connected.artMode)
        assertEquals(1, platform.tokens.tokens.size)
        assertTrue(platform.tokens.tokens.keys.single().startsWith("uuid:"))
        val tvKey = platform.tokens.tokens.keys.single()
        assertEquals(RememberedTv("127.0.0.1", plain = true, tvKey = tvKey), platform.tokens.last)

        controller.send(image)
        val uploaded = controller.awaitState { it.send is SendState.Uploaded || it.send is SendState.Failed }.send
        assertEquals(SendState.Uploaded("MY_F0049"), uploaded)
        assertContentEquals(jpeg, tv.uploads.single().bytes)

        controller.showNow()
        val shown = controller.awaitState { it.send is SendState.Shown || it.send is SendState.Failed }.send
        assertEquals(SendState.Shown("MY_F0049", confirmed = false), shown)
        assertEquals(listOf("MY_F0049"), tv.selected)
        controller.close()
    }

    @Test
    fun staleStoredTokenIsReplacedByPairingAgain() = runBlocking {
        val controller = controller()
        val tvKey = "uuid:" + run {
            controller.connect("127.0.0.1")
            controller.awaitConnected()
            platform.tokens.tokens.keys.single().removePrefix("uuid:")
        }
        platform.tokens.tokens[tvKey] = "stale"
        val again = controller()
        again.connect("127.0.0.1")
        again.awaitConnected()
        assertEquals("10722747", platform.tokens.tokens[tvKey])
        controller.close()
        again.close()
    }

    @Test
    fun pairingTimeoutIsAReadableFailure() = runBlocking {
        tv.behaviour = tv.behaviour.copy(pairing = FakeFrameTv.Pairing.TimeOut)
        val controller = controller()
        controller.connect("127.0.0.1")
        val failed = controller.awaitState { it.connection is ConnectionState.Failed }.connection
        assertIs<ConnectionState.Failed>(failed)
        assertTrue("press Allow" in failed.message)
        assertTrue(platform.tokens.tokens.isEmpty())
        controller.close()
    }

    @Test
    fun forgetRemovesTheTokenAndDisconnects() = runBlocking {
        val controller = controller()
        controller.connect("127.0.0.1")
        controller.awaitConnected()
        controller.forget()
        controller.awaitState { it.connection == ConnectionState.Disconnected }
        assertTrue(platform.tokens.tokens.isEmpty())
        assertNull(platform.tokens.last)
        controller.close()
    }

    @Test
    fun forgetFromANewScreenUsesTheRememberedTokenKey() = runBlocking {
        val first = controller()
        first.connect("127.0.0.1")
        first.awaitConnected()
        first.close()
        assertEquals(1, platform.tokens.tokens.size)
        val later = controller()
        assertEquals("127.0.0.1", later.state.value.hostInput)
        later.forget()
        later.awaitState { platform.tokens.tokens.isEmpty() && it.connection == ConnectionState.Disconnected }
        assertNull(platform.tokens.last)
        later.close()
    }

    @Test
    fun droppedConnectionGoesBackToConnect() = runBlocking {
        val controller = controller()
        controller.connect("127.0.0.1")
        controller.awaitConnected()
        tv.close()
        controller.send(image)
        val state = controller.awaitState { it.connection is ConnectionState.Failed }
        assertIs<SendState.Failed>(state.send)
        assertTrue("dropped" in (state.connection as ConnectionState.Failed).message)
        controller.close()
    }

    @Test
    fun releaseBuildsNeverTurnOnThePlainConnection() {
        val release = TvController(TestPlatform(jpeg, isDebugBuild = false), scope)
        release.onPlainConnection(true)
        assertFalse(release.state.value.plainConnection)
        assertFalse(release.state.value.developerOptionsAvailable)
    }
}
