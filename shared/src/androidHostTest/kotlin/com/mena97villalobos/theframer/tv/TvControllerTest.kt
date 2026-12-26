package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val HOST = "127.0.0.1"

/** Long enough for a request that should not have been made to arrive. */
private const val QUIET_MILLIS = 250L

/** Connecting, pairing, looking and forgetting against the fake TV, with in-memory storage. */
class TvControllerTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5, 0xFF.toByte(), 0xD9.toByte())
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

    private fun controller(on: TestPlatform = platform) = TvController(on, scope) { host, _ ->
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

    private suspend fun TvController.awaitFailed(): ConnectionState.Failed =
        assertIs<ConnectionState.Failed>(awaitState { it.connection is ConnectionState.Failed }.connection)

    /** Pairs as the user did some day before, and leaves only what the phone stored. */
    private suspend fun pairedEarlier(plain: Boolean = true) {
        val earlier = controller()
        earlier.onPlainConnection(plain)
        earlier.connect(HOST)
        earlier.awaitConnected()
        earlier.close()
        eventually { tv.openArtChannels == 0 }
        tv.remoteTokens.clear()
    }

    private suspend fun eventually(condition: () -> Boolean) =
        withTimeout(AWAIT_MILLIS) { while (!condition()) delay(20) }

    @Test
    fun connectingStoresTheTokenTheNameAndTheId() = runBlocking {
        val controller = controller()
        controller.onPlainConnection(true)
        controller.connect(HOST)
        val connected = controller.awaitConnected()
        assertEquals("5.0.0.0", connected.apiVersion)
        assertEquals("on", connected.artMode)
        assertEquals(mapOf(tv.deviceId to "11112222"), platform.tokens.tokens)
        assertEquals(RememberedTv(HOST, plain = true, tvKey = tv.deviceId, name = "Fake Frame"), platform.tokens.last)
        assertEquals("Fake Frame", controller.state.value.last?.displayName)
        controller.close()
    }

    @Test
    fun connectingAsksTheTvForNothingButItsVersionAndArtMode() = runBlocking {
        val controller = controller()
        controller.connect(HOST)
        controller.awaitConnected()
        assertEquals(listOf("api_version", "get_artmode_status"), tv.requestNames())
        controller.close()
    }

    @Test
    fun aForgottenTokenIsPairedAgainWhenTheUserAsked() = runBlocking {
        // The remote channel refuses the old token outright, as reported for TVs after a long power cut.
        for (refusal in listOf(FakeFrameTv.Pairing.TimeOut, FakeFrameTv.Pairing.Unauthorized)) {
            pairedEarlier()
            tv.forgetPairings()
            tv.behaviour = tv.behaviour.copy(staleToken = refusal, pairingDelayMillis = 200)
            val old = platform.tokens.tokens.getValue(tv.deviceId)
            val controller = controller()
            controller.connectToLast(ConnectMode.Asked)
            controller.awaitState { (it.connection as? ConnectionState.Connecting)?.needsAllow == true }
            controller.awaitConnected()
            assertEquals(listOf(old, null), tv.remoteTokens.toList(), "$refusal")
            assertTrue(platform.tokens.tokens.getValue(tv.deviceId) != "stale")
            controller.close()
            tv.behaviour = FakeFrameTv.Behaviour()
            platform.tokens.tokens.clear()
        }
    }

    @Test
    fun aTokenThatOnlyTheArtChannelRefusesIsPairedAgainToo() = runBlocking {
        pairedEarlier()
        // The fake's remote channel takes an unknown token for a new client and hands out another one.
        platform.tokens.tokens[tv.deviceId] = "stale"
        val controller = controller()
        controller.connectToLast(ConnectMode.Asked)
        controller.awaitConnected()
        assertTrue(platform.tokens.tokens.getValue(tv.deviceId) != "stale")
        controller.close()
    }

    @Test
    fun aFailedPairingKeepsTheOldTokenAndTheTv() = runBlocking {
        pairedEarlier()
        tv.forgetPairings()
        tv.behaviour = tv.behaviour.copy(pairing = FakeFrameTv.Pairing.TimeOut)
        val token = platform.tokens.tokens.getValue(tv.deviceId)
        val controller = controller()
        controller.connectToLast(ConnectMode.Asked)
        val failed = controller.awaitFailed()
        assertEquals(ConnectProblem.NotPaired, failed.problem)
        assertTrue("press Allow" in failed.message, failed.message)
        assertEquals(token, platform.tokens.tokens[tv.deviceId])
        assertEquals(HOST, platform.tokens.last?.host)
        controller.close()
    }

    @Test
    fun aQuietConnectWithAForgottenTokenStopsWithoutAskingForAllow() = runBlocking {
        pairedEarlier()
        tv.forgetPairings()
        tv.behaviour = tv.behaviour.copy(staleToken = FakeFrameTv.Pairing.TimeOut)
        val controller = controller()
        controller.connectToLast(ConnectMode.Quiet)
        assertEquals(ConnectProblem.NotPaired, controller.awaitFailed().problem)
        assertEquals(1, tv.remoteTokens.size, "a second try would have put a prompt on the TV")
        // Nobody asked, so nobody is told.
        assertEquals(TvLinkStatus.Away("Fake Frame", problem = null), controller.state.value.toLinkStatus())
        controller.close()
    }

    @Test
    fun aTvThatIsSilentHasNotForgottenThePhone() = runBlocking {
        pairedEarlier()
        tv.behaviour = tv.behaviour.copy(remoteAnswers = false)
        val hurried = TestPlatform(jpeg, timeouts = TEST_TIMEOUTS.copy(openMillis = 700, pairingMillis = 700))
        hurried.tokens.tokens += platform.tokens.tokens
        hurried.tokens.last = platform.tokens.last
        val controller = controller(hurried)
        controller.connectToLast(ConnectMode.Quiet)
        val failed = controller.awaitFailed()
        assertEquals(ConnectProblem.Other, failed.problem, failed.message)
        assertTrue("did not answer" in failed.message, failed.message)

        // Whoever asked for it gets another chance to press Allow: the TV may be ignoring a token it forgot.
        tv.remoteTokens.clear()
        controller.connectToLast(ConnectMode.Asked)
        controller.awaitState { it.connection is ConnectionState.Connecting }
        assertEquals(ConnectProblem.NotPaired, controller.awaitFailed().problem)
        assertEquals(listOf(platform.tokens.tokens[tv.deviceId], null), tv.remoteTokens.toList())
        controller.close()
    }

    @Test
    fun aQuietConnectReachesNothingItMayNot() = runBlocking {
        pairedEarlier()
        val last = checkNotNull(platform.tokens.last)
        val asked = tv.deviceInfoRequests.get()

        platform.localNetworkGranted = false
        assertStaysQuiet("without Android's permission for the local network", asked)
        platform.localNetworkGranted = true

        platform.tokens.last = last.copy(plain = false)
        assertStaysQuiet("in a debug build, to a real TV", asked)
        platform.tokens.last = last

        assertStaysQuiet("in a debug build after its switch was turned off", asked) { onPlainConnection(false) }

        platform.tokens.tokens.clear()
        val unpaired = controller()
        unpaired.connectToLast(ConnectMode.Quiet)
        delay(QUIET_MILLIS)
        assertEquals(asked, tv.deviceInfoRequests.get(), "without a stored pairing")
        assertEquals(1, tv.artConnections.get())
        Unit
    }

    /** Lets the app do all it does by itself, and checks that the TV heard none of it. */
    private suspend fun assertStaysQuiet(case: String, asked: Int, change: TvController.() -> Unit = {}) {
        val controller = controller().apply(change)
        controller.connectToLast(ConnectMode.Quiet)
        controller.check()
        delay(QUIET_MILLIS)
        assertEquals(asked, tv.deviceInfoRequests.get(), case)
        assertEquals(ConnectionState.Disconnected, controller.state.value.connection, case)
    }

    @Test
    fun aTvWhoseArtServiceIsNotUpIsAFailureThatKeepsThePairing() = runBlocking {
        val hurried = TestPlatform(jpeg, timeouts = TEST_TIMEOUTS.copy(openMillis = 1_000, requestMillis = 300))
        tv.behaviour = tv.behaviour.copy(artServiceUp = false)
        val controller = controller(hurried)
        controller.connect(HOST)
        val failed = controller.awaitFailed()
        assertEquals(ConnectProblem.Other, failed.problem)
        assertTrue("art mode did not answer" in failed.message, failed.message)
        // The Allow just pressed counts next time.
        assertEquals("11112222", hurried.tokens.tokens[tv.deviceId])
        eventually { tv.openArtChannels == 0 }
        controller.close()
    }

    @Test
    fun cancellingAConnectLeavesNoOpenChannel() = runBlocking {
        val patient = TestPlatform(jpeg, timeouts = TEST_TIMEOUTS.copy(openMillis = 1_000))
        tv.behaviour = tv.behaviour.copy(artServiceUp = false)
        val controller = controller(patient)
        controller.connect(HOST)
        eventually { tv.openArtChannels == 1 }
        controller.cancelConnect()
        controller.awaitState { it.connection == ConnectionState.Disconnected }
        eventually { tv.openArtChannels == 0 }
        controller.close()
    }

    @Test
    fun aDropIsNoticedWhileNothingIsAsked() = runBlocking {
        val controller = controller()
        controller.connect(HOST)
        controller.awaitConnected()
        tv.dropArtChannels()
        controller.awaitState { it.connection == ConnectionState.Dropped(HOST) }
        assertIs<TvLinkStatus.Away>(controller.state.value.toLinkStatus())
        controller.close()
    }

    @Test
    fun lookingFindsTheTvAwakeAsleepOrGone() = runBlocking {
        pairedEarlier()
        val controller = controller()
        assertEquals(TvLinkStatus.Away("Fake Frame"), controller.state.value.toLinkStatus())
        controller.check()
        controller.awaitState { it.presence == TvPresence.Awake }

        tv.behaviour = tv.behaviour.copy(powerState = "standby", name = "Living room")
        controller.check()
        controller.awaitState { it.presence == TvPresence.Asleep }
        assertEquals(TvLinkStatus.Away("Living room", null, TvPresence.Asleep), controller.state.value.toLinkStatus())

        tv.close()
        controller.check()
        controller.awaitState { it.presence == TvPresence.NotFound }
        // Only the device info: no pairing, no channel.
        assertTrue(tv.remoteTokens.isEmpty())
        assertEquals(1, tv.artConnections.get())
        controller.close()
    }

    @Test
    fun aTvThatIsBackIsNotCalledNotFoundAnyMore() = runBlocking {
        pairedEarlier()
        // It fell asleep during a try to connect, and answers again now.
        tv.behaviour = tv.behaviour.copy(deviceInfoDelayMillis = 2_000)
        val hurried = TestPlatform(jpeg, timeouts = TEST_TIMEOUTS.copy(openMillis = 300))
        hurried.tokens.tokens += platform.tokens.tokens
        hurried.tokens.last = platform.tokens.last
        val controller = controller(hurried)
        controller.connectToLast(ConnectMode.Asked)
        controller.awaitFailed()
        assertEquals(TvPresence.NotFound, controller.state.value.presence)
        tv.behaviour = tv.behaviour.copy(deviceInfoDelayMillis = 0)
        controller.check()
        controller.awaitState { it.presence == TvPresence.Awake }
        assertEquals(TvLinkStatus.Away("Fake Frame", null, TvPresence.Awake), controller.state.value.toLinkStatus())
        controller.close()
    }

    @Test
    fun aRefusedPermissionIsSaidOnTheTvsScreen() {
        platform.tokens.last = RememberedTv(HOST, plain = true, name = "Fake Frame")
        val controller = controller()
        controller.onLocalNetworkDenied()
        val failed = assertIs<ConnectionState.Failed>(controller.state.value.connection)
        assertTrue("phone's settings" in failed.message, failed.message)
    }

    @Test
    fun oneSearchThatFailsDoesNotTakeTheOtherWithIt() = runBlocking {
        val found = searchEach({ error("no multicast here") }, { listOf(HOST) }, { listOf(HOST, "10.0.0.9") })
        assertEquals(listOf(HOST, "10.0.0.9"), found)
        assertFailsWith<IllegalStateException> { searchEach({ error("no Wi-Fi") }, { error("no Wi-Fi") }) }
        Unit
    }

    @Test
    fun anotherDeviceAtTheTvsAddressIsNeverPairedWith() = runBlocking {
        val release = TestPlatform(jpeg, isDebugBuild = false)
        release.tokens.last = RememberedTv(HOST, plain = false, tvKey = "uuid:another-tv", name = "Living room")
        release.tokens.tokens["uuid:another-tv"] = "555"
        val controller = controller(release)
        controller.check()
        controller.awaitState { it.presence == TvPresence.NotFound }
        // Not even when the user asks for the TV: it is looked for by its id, and this is not it.
        controller.connectToLast(ConnectMode.Asked)
        assertEquals(ConnectProblem.Moved, controller.awaitFailed().problem)
        assertEquals(1, release.searches.get())
        assertTrue(tv.remoteTokens.isEmpty(), "the token of one TV was shown to another")
        controller.close()
    }

    @Test
    fun theFakeTvIsTheSameOneAfterARestart() = runBlocking {
        pairedEarlier()
        platform.tokens.last = platform.tokens.last?.copy(tvKey = "uuid:its-id-before-the-restart")
        val controller = controller()
        controller.connectToLast(ConnectMode.Asked)
        controller.awaitConnected()
        assertEquals(tv.deviceId, platform.tokens.last?.tvKey)
        controller.close()
    }

    @Test
    fun aCheckNoticesThatTheConnectionDiedInSilence() = runBlocking {
        val alert = TestPlatform(jpeg, timeouts = TEST_TIMEOUTS.copy(idleMillis = ALWAYS_STALE, probeMillis = 300))
        val controller = controller(alert)
        controller.onPlainConnection(true)
        controller.connect(HOST)
        controller.awaitConnected()
        tv.goSilent()
        controller.check()
        // It comes back by itself: the TV answers a new connection.
        eventually { tv.artConnections.get() == 2 }
        controller.awaitConnected()
        controller.close()
    }

    @Test
    fun aTvThatMovedToAnotherAddressIsFoundByItsId() = runBlocking {
        pairedEarlier()
        val release = TestPlatform(jpeg, isDebugBuild = false)
        release.tokens.tokens += platform.tokens.tokens
        release.tokens.last = checkNotNull(platform.tokens.last).copy(host = "192.168.1.20", plain = false)
        release.found = listOf(HOST)
        val controller = TvController(release, scope) { host, _ ->
            // Nothing listens at the old address any more.
            TvEndpoint(HOST, tls = false, wsPort = tv.wsPort, restPort = if (host == HOST) tv.httpPort else 1)
        }
        controller.connectToLast(ConnectMode.Quiet)
        controller.awaitState { it.connection is ConnectionState.Connected }
        assertEquals(HOST, release.tokens.last?.host)
        assertEquals(1, release.searches.get())
        controller.close()
    }

    /** A phone whose TV is not at its address any more; the search for it lasts until [searchEnds]. */
    private suspend fun phoneWithoutItsTv(searchEnds: CompletableDeferred<Unit>): TestPlatform {
        val release = TestPlatform(jpeg, isDebugBuild = false)
        release.tokens.tokens["uuid:moved"] = "555"
        release.tokens.last = RememberedTv("192.168.1.20", plain = false, tvKey = "uuid:moved", name = "Living room")
        release.searchEnds = searchEnds
        return release
    }

    private fun lostController(release: TestPlatform) = TvController(release, scope) { _, _ ->
        TvEndpoint(HOST, tls = false, wsPort = tv.wsPort, restPort = 1)
    }

    @Test
    fun theSearchForAMissingTvIsStillConnecting() = runBlocking {
        val searchEnds = CompletableDeferred<Unit>()
        val release = phoneWithoutItsTv(searchEnds)
        val controller = lostController(release)
        controller.connectToLast(ConnectMode.Asked)
        eventually { release.searches.get() == 1 }
        // With "did not answer, try again" on screen, a tap on it would be lost: the app is still at it.
        assertEquals(ConnectionState.Connecting("192.168.1.20", needsAllow = false), controller.state.value.connection)
        searchEnds.complete(Unit)
        assertEquals(ConnectProblem.NotFound, controller.awaitFailed().problem)
        controller.close()
    }

    @Test
    fun cancelEndsTheSearchForAMissingTv() = runBlocking {
        val release = phoneWithoutItsTv(CompletableDeferred())
        val controller = lostController(release)
        controller.connectToLast(ConnectMode.Asked)
        eventually { release.searches.get() == 1 }
        controller.cancelConnect()
        controller.awaitState { it.connection == ConnectionState.Disconnected }
        // And the next tap is heard.
        controller.connectToLast(ConnectMode.Asked)
        eventually { release.searches.get() == 2 }
        controller.cancelConnect()
        controller.close()
    }

    @Test
    fun aDebugBuildNeverSearchesForTheTvByItself() = runBlocking {
        pairedEarlier()
        platform.found = listOf(HOST)
        tv.close()
        val controller = controller()
        controller.connectToLast(ConnectMode.Quiet)
        controller.awaitFailed()
        assertEquals(0, platform.searches.get())
        controller.close()
    }

    @Test
    fun forgetRemovesTheTokenAndDisconnects() = runBlocking {
        val controller = controller()
        controller.connect(HOST)
        controller.awaitConnected()
        controller.forget()
        controller.awaitState { it.connection == ConnectionState.Disconnected && it.last == null }
        assertTrue(platform.tokens.tokens.isEmpty())
        assertNull(platform.tokens.last)
        assertEquals("", controller.finder.state.value.hostInput)
        assertEquals(TvLinkStatus.None, controller.state.value.toLinkStatus())
        controller.close()
    }

    @Test
    fun forgetWithoutAConnectionUsesTheRememberedTokenKey() = runBlocking {
        pairedEarlier()
        val later = controller()
        assertEquals(HOST, later.finder.state.value.hostInput)
        later.forget()
        later.awaitState { it.last == null }
        assertTrue(platform.tokens.tokens.isEmpty())
        later.close()
    }

    @Test
    fun releaseBuildsNeverTurnOnThePlainConnection() {
        val release = TvController(TestPlatform(jpeg, isDebugBuild = false), scope)
        release.onPlainConnection(true)
        assertFalse(release.state.value.plainConnection)
        assertFalse(release.state.value.developerOptionsAvailable)
    }
}
