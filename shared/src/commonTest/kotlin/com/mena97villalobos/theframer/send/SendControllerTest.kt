package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val file = ExportedImage(path = "/exports/a.jpg", width = 3840, height = 2160, sizeBytes = 9)
private val dropped = TvOutcome.Failed("The connection dropped.", onTv = false)

/** Answers each delivery with the next of [outcomes], once [gate] opens. */
private class ScriptedLink(vararg outcomes: TvOutcome) : TvLink {
    private val left = outcomes.toMutableList()
    val delivered = mutableListOf<ExportedImage>()
    var gate = CompletableDeferred(Unit)
    override val status = MutableStateFlow<TvLinkStatus>(TvLinkStatus.None)

    override fun connectToLastTv() = Unit

    override suspend fun deliver(image: ExportedImage, onStep: (TvStep) -> Unit): TvOutcome {
        onStep(TvStep.Sending(null))
        gate.await()
        delivered += image
        return left.removeFirst()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SendControllerTest {
    private var prepared = 0
    private val said = mutableListOf<String>()
    private val request = SendRequest("Olive Trees", "https://example.org/small.jpg") {
        prepared++
        file
    }

    private fun TestScope.controllerFor(link: TvLink) = SendController(link, this) { said += it }

    /** Starts [request] and stops in the middle of its upload, with the sheet closed. */
    private fun TestScope.closedInTheMiddle(link: ScriptedLink): SendController {
        link.gate = CompletableDeferred()
        return controllerFor(link).also {
            it.send(request)
            runCurrent()
            it.close()
        }
    }

    @Test
    fun preparesSendsAndEndsShown() = runTest {
        val link = ScriptedLink(TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        assertEquals(SendStage.Preparing, controller.progress.value?.stage)
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.Shown), controller.progress.value?.stage)
        assertEquals(listOf(file), link.delivered)
        assertTrue(said.isEmpty(), "the sheet is open and says it")
    }

    @Test
    fun tryingAgainSendsTheSameFileAndDoesNotPrepareItTwice() = runTest {
        val link = ScriptedLink(TvOutcome.Failed("The TV refused.", onTv = true), TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        advanceUntilIdle()
        controller.retry()
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.Shown), controller.progress.value?.stage)
        // The TV link knows a picture by its path: the same path is what keeps it from being uploaded twice.
        assertEquals(listOf(file.path, file.path), link.delivered.map { it.path })
        assertEquals(1, prepared)
    }

    @Test
    fun aPictureProblemIsShownInItsOwnWordsAndNeverReachesTheTv() = runTest {
        val link = ScriptedLink()
        val controller = controllerFor(link)
        controller.send(SendRequest("Broken", null) { throw PictureProblem("The download was cut off. Try again.") })
        advanceUntilIdle()
        assertEquals(SendStage.NotPrepared("The download was cut off. Try again."), controller.progress.value?.stage)
        assertTrue(link.delivered.isEmpty())
    }

    @Test
    fun anyOtherFailureNeverShowsItsTechnicalText() = runTest {
        val controller = controllerFor(ScriptedLink())
        controller.send(SendRequest("Broken", null) { error("open failed: ENOSPC (No space left on device)") })
        advanceUntilIdle()
        val stage = SendStage.NotPrepared("The picture could not be prepared. Try again.")
        assertEquals(stage, controller.progress.value?.stage)
    }

    @Test
    fun tryingAgainAfterAPictureThatCouldNotBePreparedPreparesItAgain() = runTest {
        val link = ScriptedLink(TvOutcome.Shown)
        val controller = controllerFor(link)
        var tries = 0
        controller.send(SendRequest("Late", null) { if (tries++ == 0) throw PictureProblem("Offline.") else file })
        advanceUntilIdle()
        controller.retry()
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.Shown), controller.progress.value?.stage)
    }

    @Test
    fun aFailureOpensTheClosedSheetAgain() = runTest {
        val link = ScriptedLink(dropped)
        val controller = closedInTheMiddle(link)
        assertEquals(false, controller.progress.value?.open)
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(SendProgress("Olive Trees", request.preview, SendStage.Ended(dropped)), controller.progress.value)
        assertTrue(said.isEmpty(), "$said")
    }

    @Test
    fun aGoodEndWithTheSheetClosedIsSaidOnceAndForgotten() = runTest {
        val link = ScriptedLink(TvOutcome.Shown)
        val controller = closedInTheMiddle(link)
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("On your TV"), said)
        assertNull(controller.progress.value)
    }

    @Test
    fun anUnconfirmedEndWithTheSheetClosedDoesNotClaimToBeOnTheTv() = runTest {
        val link = ScriptedLink(TvOutcome.Unconfirmed)
        val controller = closedInTheMiddle(link)
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("Sent. Check the TV's screen."), said)
        assertNull(controller.progress.value)
    }

    @Test
    fun aSecondPictureIsRefusedInWordsAndDoesNotReplaceTheFirst() = runTest {
        val link = ScriptedLink(TvOutcome.Shown)
        val controller = closedInTheMiddle(link)
        controller.send(SendRequest("Another", null) { file })
        assertEquals(listOf("Still sending Olive Trees. Try again when it is done."), said)
        assertEquals("Olive Trees", controller.progress.value?.title)
        assertEquals(true, controller.progress.value?.open)
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, link.delivered.size)
    }

    @Test
    fun cancellingStopsTheSendAndClosesTheSheet() = runTest {
        val link = ScriptedLink(TvOutcome.Shown)
        val controller = closedInTheMiddle(link)
        controller.cancel()
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertNull(controller.progress.value)
        assertTrue(link.delivered.isEmpty())
    }

    @Test
    fun aPictureWaitsForTheFirstTvAndGoesByItself() = runTest {
        val link = ScriptedLink(TvOutcome.NoTv, TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        advanceUntilIdle()
        controller.sendOnceConnected()
        advanceUntilIdle()
        assertEquals(false, controller.progress.value?.open)
        assertEquals(1, link.delivered.size)

        link.status.value = TvLinkStatus.Connecting("Living room", needsAllow = true)
        advanceUntilIdle()
        assertEquals(1, link.delivered.size, "pairing is not connected yet")

        link.status.value = TvLinkStatus.Ready("Living room")
        advanceUntilIdle()
        assertEquals(
            SendProgress("Olive Trees", request.preview, SendStage.Ended(TvOutcome.Shown)),
            controller.progress.value,
        )
        assertEquals(1, prepared)
    }

    @Test
    fun askingForTheTvTwiceLeavesNoSecondWaiterBehind() = runTest {
        val link = ScriptedLink(TvOutcome.NoTv, TvOutcome.NoTv, TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        advanceUntilIdle()
        controller.sendOnceConnected()
        runCurrent()
        controller.open()
        controller.sendOnceConnected()
        runCurrent()
        controller.cancel()

        // Nobody told this one to wait, so a TV that connects now is no reason to send it.
        controller.send(SendRequest("Another", null) { file })
        advanceUntilIdle()
        link.status.value = TvLinkStatus.Ready("Living room")
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.NoTv), controller.progress.value?.stage)
    }

    @Test
    fun aWaitingPictureThatWasDismissedIsNotSentLater() = runTest {
        val link = ScriptedLink(TvOutcome.NoTv, TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        advanceUntilIdle()
        controller.sendOnceConnected()
        controller.open()
        controller.close()
        link.status.value = TvLinkStatus.Ready("Living room")
        advanceUntilIdle()
        assertNull(controller.progress.value)
        assertEquals(1, link.delivered.size)
    }

    @Test
    fun closingASheetThatIsNotShowingLeavesAWaitingPictureAlone() = runTest {
        // What a picture shared from another app does: it closes the sheet that would lie over the editor.
        val link = ScriptedLink(TvOutcome.NoTv, TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        advanceUntilIdle()
        controller.sendOnceConnected()
        controller.close()
        link.status.value = TvLinkStatus.Ready("Living room")
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.Shown), controller.progress.value?.stage)
    }

    @Test
    fun closingAFinishedSheetForgetsTheSend() = runTest {
        val controller = controllerFor(ScriptedLink(TvOutcome.Shown))
        controller.send(request)
        advanceUntilIdle()
        controller.close()
        assertNull(controller.progress.value)
    }

    @Test
    fun aNewPictureTakesThePlaceOfOneThatWaits() = runTest {
        val link = ScriptedLink(TvOutcome.NoTv, TvOutcome.NoTv, TvOutcome.Shown)
        val controller = controllerFor(link)
        controller.send(request)
        advanceUntilIdle()
        controller.sendOnceConnected()
        controller.send(SendRequest("Another", null) { file.copy(path = "/exports/b.jpg") })
        advanceUntilIdle()
        link.status.value = TvLinkStatus.Ready("Living room")
        advanceUntilIdle()
        // The first one no longer waits, and the second was not told to.
        assertEquals(listOf("/exports/a.jpg", "/exports/b.jpg"), link.delivered.map { it.path })
        assertEquals("Another", controller.progress.value?.title)
    }
}
