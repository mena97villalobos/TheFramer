package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.D2dLimits
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val HOST = "127.0.0.1"

/** The number in the id the fake gives its first upload. */
private const val FIRST_UPLOAD = 49

/** One tap on "Send to TV" from outside the TV screen, against the fake TV, when all goes well and when it does not. */
class TvLinkTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
    private val image = picture("/exports/a.jpg")
    private lateinit var tv: FakeFrameTv
    private lateinit var scope: CoroutineScope
    private lateinit var platform: TestPlatform
    private lateinit var controller: TvController
    private lateinit var link: TvLink

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv(behaviour = FakeFrameTv.Behaviour(answerSelect = true)).start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        start()
    }

    /** The app, paired with the TV some day before unless [paired] is false. */
    private fun start(
        paired: Boolean = true,
        content: ByteArray = jpeg,
        timeouts: FrameTvTimeouts = TEST_TIMEOUTS,
        limits: D2dLimits = D2dLimits(),
    ) {
        platform = TestPlatform(content, timeouts = timeouts, limits = limits)
        if (paired) {
            tv.acceptToken("555")
            platform.tokens.tokens[tv.deviceId] = "555"
            platform.tokens.last = RememberedTv(HOST, plain = true, tvKey = tv.deviceId, name = "Fake Frame")
        }
        restart()
    }

    /** The same phone after the app was closed and opened again. */
    private fun restart() {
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

    private fun picture(path: String, title: String? = null) = ExportedImage(
        path = path,
        width = 3840,
        height = 2160,
        sizeBytes = 7,
        credit = title?.let { ArtworkCredit(it, "Vincent van Gogh", "1889", "The Met", "", "CC0") },
    )

    private suspend fun deliver(
        picture: ExportedImage = image,
        steps: MutableList<TvStep> = CopyOnWriteArrayList(),
    ): TvOutcome = withTimeout(AWAIT_MILLIS) { link.deliver(picture) { steps += it } }

    private suspend fun eventually(condition: () -> Boolean) =
        withTimeout(AWAIT_MILLIS) { while (!condition()) delay(20) }

    @Test
    fun connectsToTheKnownTvUploadsAndShows() = runBlocking {
        val steps = CopyOnWriteArrayList<TvStep>()
        assertEquals(TvOutcome.Shown, deliver(steps = steps))
        assertContentEquals(jpeg, tv.uploads.single().bytes)
        assertEquals(listOf("MY_F0049"), tv.selected)
        assertIs<TvStep.Connecting>(steps.first())
        assertEquals(TvStep.Showing, steps.last())
        val status = withTimeout(AWAIT_MILLIS) { link.status.first { it is TvLinkStatus.Ready } }
        assertEquals(TvLinkStatus.Ready("Fake Frame"), status)
        // Exactly what the real TV has been sent since 0.1.3, and nothing in between.
        assertEquals(listOf("api_version", "get_artmode_status", "send_image", "select_image"), tv.requestNames())
        assertEquals(listOf<String?>("555"), tv.remoteTokens.toList())
    }

    @Test
    fun theTvIsAskedToShowThePictureOnlyOnceItKnowsIt() = runBlocking {
        tv.behaviour = tv.behaviour.copy(refuseEarlySelect = true, imageAddedDelayMillis = 400)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
    }

    @Test
    fun aSecondPictureUsesTheOpenConnection() = runBlocking {
        deliver()
        val steps = CopyOnWriteArrayList<TvStep>()
        deliver(picture("/exports/b.jpg"), steps)
        assertEquals(2, tv.uploads.size)
        assertEquals(1, tv.artConnections.get())
        assertTrue(steps.none { it is TvStep.Connecting }, "$steps")
    }

    @Test
    fun aTvThatNeverConfirmsIsSentNotShown() = runBlocking {
        tv.behaviour = tv.behaviour.copy(answerSelect = false)
        assertEquals(TvOutcome.Unconfirmed, deliver())
        assertEquals(1, tv.artConnections.get(), "a TV that answers the question is not reconnected")
    }

    @Test
    fun sendingTheSameExportAgainOnlyShowsIt() = runBlocking {
        deliver()
        controller.close()
        restart()
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
        assertEquals(listOf("MY_F0049", "MY_F0049"), tv.selected)
    }

    @Test
    fun anExportThatWasDeletedOnTheTvIsUploadedAgain() = runBlocking {
        deliver()
        tv.library.photos.clear()
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
        assertEquals("MY_F0050", tv.selected.last())
    }

    @Test
    fun aReusedPictureTheTvRefusesToShowIsUploadedAgain() = runBlocking {
        deliver()
        // Its list cannot be read, so only showing the picture tells that it is gone.
        tv.behaviour = tv.behaviour.copy(contentListText = "no list", refuseSelectOf = setOf("MY_F0049"))
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
        assertEquals("MY_F0050", tv.selected.last())
    }

    @Test
    fun aFailedShowIsRetriedWithoutASecondUpload() = runBlocking {
        tv.behaviour = tv.behaviour.copy(refuseSelectOf = setOf("MY_F0049"))
        val failed = assertIs<TvOutcome.Failed>(deliver())
        assertTrue(failed.onTv)
        tv.behaviour = tv.behaviour.copy(refuseSelectOf = emptySet())
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
    }

    @Test
    fun aPictureTheTvListsButWillNotShowIsNeverSentTwice() = runBlocking {
        // Busy, a general failure, no permission: none of them says that the picture is gone.
        for (code in listOf("-10", "-1", "-2")) {
            tv.behaviour = tv.behaviour.copy(refuseSelectOf = setOf("MY_F0049"), refuseSelectWith = code)
            repeat(3) { assertTrue(assertIs<TvOutcome.Failed>(deliver()).onTv, code) }
            assertEquals(1, tv.uploads.size, code)
        }
        // This one does, whatever the list says.
        tv.behaviour = tv.behaviour.copy(refuseSelectWith = "-4")
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
    }

    @Test
    fun withoutAReadableListOnlyABusyTvIsSentNothing() = runBlocking {
        deliver()
        tv.behaviour = tv.behaviour.copy(
            contentListText = "no list",
            refuseSelectOf = setOf("MY_F0049"),
            refuseSelectWith = "-10",
        )
        assertTrue(assertIs<TvOutcome.Failed>(deliver()).onTv)
        assertEquals(1, tv.uploads.size)
        // The code this TV has for a missing picture was never seen, so any other one may mean that.
        tv.behaviour = tv.behaviour.copy(refuseSelectWith = "-1")
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
    }

    @Test
    fun aBlankListDoesNotSayThatAPictureIsGone() = runBlocking {
        deliver()
        tv.behaviour = tv.behaviour.copy(contentListText = "")
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
        assertEquals(listOf("MY_F0049", "MY_F0049"), tv.selected)
        // An empty list does.
        tv.behaviour = tv.behaviour.copy(contentListText = "[]")
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
    }

    @Test
    fun aConnectionThatDroppedWhileIdleIsOpenedAgain() = runBlocking {
        deliver()
        tv.dropArtChannels()
        withTimeout(AWAIT_MILLIS) { controller.state.first { it.connection is ConnectionState.Dropped } }
        assertEquals(TvOutcome.Shown, deliver(picture("/exports/b.jpg")))
        assertEquals(2, tv.uploads.size)
        assertEquals(2, tv.artConnections.get())
    }

    @Test
    fun aConnectionThatDiedInSilenceIsAskedAndOpenedAgainOnce() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(idleMillis = 200, probeMillis = 300))
        deliver()
        tv.goSilent()
        delay(400)
        assertEquals(TvOutcome.Shown, deliver(picture("/exports/b.jpg")))
        assertEquals(2, tv.uploads.size)
        assertEquals(2, tv.artConnections.get())
    }

    @Test
    fun aTvThatFallsSilentAfterTheUploadIsShownThePictureItHas() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(selectMillis = 300, probeMillis = 300))
        tv.behaviour = tv.behaviour.copy(silentAfterUpload = true)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
        assertEquals(listOf("MY_F0049"), tv.selected)
        assertEquals(2, tv.artConnections.get())
    }

    @Test
    fun aMissingConfirmationIsLookedUpInTheTvsList() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(imageAddedMillis = 300))
        tv.library.photos += listOf("MY_F0001", "MY_F0002")
        tv.behaviour = tv.behaviour.copy(confirmUploads = false)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(listOf("MY_F0049"), tv.selected)
        assertEquals(1, tv.uploads.size)
    }

    @Test
    fun anUploadNobodyConfirmsIsNotSentTwiceWhenTriedAgain() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(imageAddedMillis = 300))
        // The TV keeps the picture but neither says so nor gives a list that can be read.
        tv.behaviour = tv.behaviour.copy(confirmUploads = false, contentListText = "[broken")
        val failed = assertIs<TvOutcome.Failed>(deliver())
        assertFalse(failed.onTv)
        tv.behaviour = tv.behaviour.copy(contentListText = null)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
        assertEquals(listOf("MY_F0049"), tv.selected)
    }

    @Test
    fun aNewCopyNobodyConfirmsIsFoundThoughAnOlderOneWasKnown() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(imageAddedMillis = 1_000))
        deliver()
        tv.library.photos.clear()
        // The list says that the old copy is gone. Once the new one is there, it cannot be read any more.
        tv.behaviour = tv.behaviour.copy(confirmUploads = false)
        val sending = scope.async { link.deliver(image) {} }
        eventually { tv.uploads.size == 2 }
        tv.behaviour = tv.behaviour.copy(contentListText = "[broken")
        assertFalse(assertIs<TvOutcome.Failed>(withTimeout(AWAIT_MILLIS) { sending.await() }).onTv)

        tv.behaviour = tv.behaviour.copy(contentListText = null)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
        assertEquals("MY_F0050", tv.selected.last())
    }

    @Test
    fun aCopyABatchCouldNotConfirmIsFoundOnceTheOlderOneIsKnownToBeGone() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(imageAddedMillis = 300))
        platform.exports = listOf(KeptExport(image.path, savedAtMillis = 1_000))
        deliver()
        tv.library.photos.clear()
        // A batch relies on nothing but the list, so it sends the picture again; the older copy stays in the log.
        tv.behaviour = tv.behaviour.copy(confirmUploads = false, contentListText = "[broken")
        controller.batch.loadExports()
        withTimeout(AWAIT_MILLIS) { controller.batch.state.first { it.exports.isNotEmpty() } }
        controller.batch.toggle(image.path)
        controller.batch.sendSelected()
        val batch = withTimeout(AWAIT_MILLIS) { controller.batch.state.first { it.notice != null } }
        assertEquals(NoticeTone.Failed, batch.notice?.tone)
        assertEquals(2, tv.uploads.size)

        tv.behaviour = tv.behaviour.copy(contentListText = null)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
        assertEquals("MY_F0050", tv.selected.last())
    }

    /** A TV that shows nothing, not even what it was sent a moment ago, and whose list does not tell what it has. */
    private fun showNothing(code: String) {
        val everything = (FIRST_UPLOAD..FIRST_UPLOAD + 10).map { "MY_F00$it" }.toSet()
        tv.behaviour = tv.behaviour.copy(
            contentListText = "no list",
            refuseSelectOf = everything,
            refuseSelectWith = code,
        )
    }

    @Test
    fun aTvThatShowsNothingDoesNotGetACopyWithEachTry() = runBlocking {
        showNothing("-1")
        repeat(4) { assertTrue(assertIs<TvOutcome.Failed>(deliver()).onTv) }
        assertEquals(1, tv.uploads.size)

        // It shows pictures again, and the copy it has is enough.
        tv.behaviour = tv.behaviour.copy(refuseSelectOf = emptySet())
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)

        // After that, a refusal can mean again that the picture is gone.
        tv.behaviour = tv.behaviour.copy(refuseSelectOf = setOf("MY_F0049"))
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(2, tv.uploads.size)
    }

    @Test
    fun anOlderCopyIsReplacedOnceUnlessTheTvSaysThatItIsMissing() = runBlocking {
        deliver()
        showNothing("-1")
        repeat(3) { assertTrue(assertIs<TvOutcome.Failed>(deliver()).onTv) }
        assertEquals(2, tv.uploads.size)

        tv.behaviour = tv.behaviour.copy(refuseSelectOf = setOf("MY_F0050"), refuseSelectWith = "-4")
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(3, tv.uploads.size)
    }

    @Test
    fun theTvsReasonForRefusingAPictureIsSaid() = runBlocking {
        tv.behaviour = tv.behaviour.copy(refuseTransfer = "-11")
        val failed = assertIs<TvOutcome.Failed>(deliver())
        assertEquals("The TV is full. Delete some pictures there, then send this one again.", failed.message)
        assertFalse(failed.onTv)
    }

    @Test
    fun aTransferThatStallsEndsInAReadableFailure() = runBlocking {
        val large = ByteArray(24 * 1024 * 1024)
        start(content = large, limits = D2dLimits(stallMillis = 500, drainMillis = 500))
        tv.behaviour = tv.behaviour.copy(stallTransfer = true)
        val failed = assertIs<TvOutcome.Failed>(deliver())
        assertTrue("cut off" in failed.message, failed.message)
        // The connection is free again: the next picture goes through.
        tv.behaviour = tv.behaviour.copy(stallTransfer = false)
        assertEquals(TvOutcome.Shown, deliver(picture("/exports/b.jpg")))
    }

    @Test
    fun cancellingHalfWayLeavesNothingOnTheTvAndTheNextSendWorks() = runBlocking {
        val large = ByteArray(24 * 1024 * 1024)
        start(content = large)
        tv.behaviour = tv.behaviour.copy(stallTransfer = true)
        val steps = CopyOnWriteArrayList<TvStep>()
        val sending = scope.launch { link.deliver(image) { step -> steps += step } }
        eventually { steps.any { it is TvStep.Sending && (it.fraction ?: 0f) > 0f } }
        withTimeout(5_000) { sending.cancelAndJoin() }
        assertTrue(tv.uploads.isEmpty())
        tv.behaviour = tv.behaviour.copy(stallTransfer = false)
        assertEquals(TvOutcome.Shown, deliver(picture("/exports/b.jpg")))
        assertEquals(1, tv.uploads.size)
    }

    @Test
    fun aForgottenPairingIsPairedAgainBecauseTheUserAskedToSend() = runBlocking {
        tv.forgetPairings()
        tv.behaviour = tv.behaviour.copy(staleToken = FakeFrameTv.Pairing.TimeOut, pairingDelayMillis = 200)
        val steps = CopyOnWriteArrayList<TvStep>()
        assertEquals(TvOutcome.Shown, deliver(steps = steps))
        assertTrue(TvStep.Connecting(needsAllow = true) in steps, "$steps")
    }

    @Test
    fun aTvThatIsOffIsAReadableFailureAndTheNextTryArrivesOnce() = runBlocking {
        tv.close()
        val failed = assertIs<TvOutcome.Failed>(deliver())
        assertTrue("did not answer" in failed.message, failed.message)
        assertEquals(TvPresence.NotFound, assertIs<TvLinkStatus.Away>(controller.state.value.toLinkStatus()).presence)
        tv = FakeFrameTv(behaviour = FakeFrameTv.Behaviour(answerSelect = true)).start()
        // The same TV, on again.
        tv.acceptToken("555")
        platform.tokens.tokens[tv.deviceId] = "555"
        platform.tokens.last = platform.tokens.last?.copy(tvKey = tv.deviceId)
        assertEquals(TvOutcome.Shown, deliver())
        assertEquals(1, tv.uploads.size)
    }

    @Test
    fun aConnectionThatKtorCancelsIsADroppedOneNotASilentEnd() = runBlocking {
        val platform = TestPlatform(jpeg)
        val connector = TvConnector(platform) { host, _ ->
            TvEndpoint(host, tls = false, wsPort = tv.wsPort, restPort = tv.httpPort)
        }
        val keeper = TvConnectionKeeper(connector, platform, scope) {}
        keeper.open(TvTarget(HOST, plain = true), ConnectMode.Asked)
        var runs = 0
        val result = keeper.withSession {
            runs++
            throw CancellationException("WebSocket session closed with code GOING_AWAY.")
        }
        assertIs<FrameTvException.ConnectionLost>(result?.exceptionOrNull())
        assertEquals(2, runs, "it is tried once more on a new connection")
        keeper.disconnect()
        connector.close()
    }

    /** Sends while the TV waits for somebody to press Allow, which takes longer than any test. */
    private suspend fun sendingBehindAPrompt(): Deferred<TvOutcome> {
        platform.tokens.tokens.clear()
        tv.behaviour = tv.behaviour.copy(pairingDelayMillis = 60_000)
        val sending = scope.async { link.deliver(image) {} }
        eventually { (controller.state.value.connection as? ConnectionState.Connecting)?.needsAllow == true }
        return sending
    }

    @Test
    fun cancelOnTheTvsScreenEndsTheConnectOfASend() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(pairingMillis = 60_000))
        val sending = sendingBehindAPrompt()
        // The TV's screen opens behind the closed sheet, waits its turn, and somebody taps Cancel there.
        controller.connectToLast(ConnectMode.Quiet)
        controller.cancelConnect()
        val outcome = withTimeout(5_000) { sending.await() }
        assertEquals(ConnectionState.Disconnected, controller.state.value.connection)
        val message = assertIs<TvOutcome.Failed>(outcome).message
        assertTrue("stopped" in message, message)

        tv.behaviour = tv.behaviour.copy(pairingDelayMillis = 0)
        assertEquals(TvOutcome.Shown, deliver())
    }

    @Test
    fun forgettingTheTvWhileASendWaitsForAllowSendsNothing() = runBlocking {
        start(timeouts = TEST_TIMEOUTS.copy(pairingMillis = 60_000))
        val sending = sendingBehindAPrompt()
        controller.forget()
        assertIs<TvOutcome.Failed>(withTimeout(5_000) { sending.await() })
        withTimeout(5_000) { controller.state.first { it.last == null } }
        assertTrue(tv.uploads.isEmpty())
        assertTrue(platform.tokens.tokens.isEmpty())
        assertEquals(ConnectionState.Disconnected, controller.state.value.connection)
    }

    @Test
    fun aSendThatWaitsItsTurnIsForgottenWithTheTv() = runBlocking {
        tv.behaviour = tv.behaviour.copy(deviceInfoDelayMillis = 1_000)
        controller.onPlainConnection(true)
        controller.connectToLast(ConnectMode.Quiet)
        eventually { tv.deviceInfoRequests.get() == 1 }
        val sending = scope.async { link.deliver(image) {} }
        delay(200)
        controller.forget()
        assertIs<TvOutcome.Failed>(withTimeout(AWAIT_MILLIS) { sending.await() })
        withTimeout(AWAIT_MILLIS) { controller.state.first { it.last == null } }
        assertEquals(1, tv.deviceInfoRequests.get(), "the send must not connect after the TV was forgotten")
        assertTrue(tv.uploads.isEmpty())
    }

    @Test
    fun forgettingTheTvEndsASendAndDoesNotConnectAgain() = runBlocking {
        tv.behaviour = tv.behaviour.copy(confirmUploads = false)
        val sending = scope.async { link.deliver(image) {} }
        eventually { tv.uploads.isNotEmpty() }
        controller.forget()
        val outcome = withTimeout(AWAIT_MILLIS) { sending.await() }
        assertIs<TvOutcome.Failed>(outcome)
        withTimeout(AWAIT_MILLIS) { controller.state.first { it.last == null } }
        assertEquals(1, tv.artConnections.get())
        assertTrue(platform.tokens.tokens.isEmpty())
        assertEquals(TvLinkStatus.None, controller.state.value.toLinkStatus())
    }

    @Test
    fun withoutAKnownTvItSaysSo() = runBlocking {
        start(paired = false)
        assertEquals(TvLinkStatus.None, link.status.value)
        assertEquals(TvOutcome.NoTv, deliver())
        assertEquals(0, tv.deviceInfoRequests.get())
    }

    @Test
    fun withoutThePhonesPermissionItSaysWhereToGiveIt() = runBlocking {
        platform.localNetworkGranted = false
        val failed = assertIs<TvOutcome.Failed>(deliver())
        assertTrue("phone's settings" in failed.message, failed.message)
        assertEquals(0, tv.deviceInfoRequests.get())
    }

    @Test
    fun aSentPictureKeepsItsNameOnTheTv() = runBlocking {
        deliver(picture("/exports/olive.jpg", title = "Olive Trees"))
        controller.library.refresh()
        val state = withTimeout(AWAIT_MILLIS) { controller.library.state.first { it.loaded != null } }
        val picture = state.loaded?.pictures?.single()
        assertEquals("Olive Trees", picture?.displayTitle)
        assertEquals("Vincent van Gogh", picture?.artist)
    }
}
