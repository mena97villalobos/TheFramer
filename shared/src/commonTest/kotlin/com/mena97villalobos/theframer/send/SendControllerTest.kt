package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val file = ExportedImage(path = "/exports/a.jpg", width = 3840, height = 2160, sizeBytes = 9)

/** Answers each delivery with the next of [outcomes], once [gate] opens. */
private class ScriptedLink(private val outcomes: MutableList<TvOutcome>) : TvLink {
    val delivered = mutableListOf<ExportedImage>()
    var gate = CompletableDeferred(Unit)
    override val status: StateFlow<TvLinkStatus> = MutableStateFlow(TvLinkStatus.None)

    override fun connectToLastTv() = Unit

    override suspend fun deliver(image: ExportedImage, onStep: (TvStep) -> Unit): TvOutcome {
        onStep(TvStep.Sending(null))
        gate.await()
        delivered += image
        return outcomes.removeFirst()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SendControllerTest {
    private var prepared = 0
    private val request = SendRequest("Olive Trees", "https://example.org/small.jpg") {
        prepared++
        file
    }

    @Test
    fun preparesSendsAndEndsShown() = runTest {
        val link = ScriptedLink(mutableListOf(TvOutcome.Shown))
        val controller = SendController(link, this)
        controller.send(request)
        assertEquals(SendStage.Preparing, controller.progress.value?.stage)
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.Shown), controller.progress.value?.stage)
        assertEquals(listOf(file), link.delivered)
    }

    @Test
    fun tryingAgainDoesNotPrepareThePictureTwice() = runTest {
        val link = ScriptedLink(mutableListOf(TvOutcome.Failed("The TV is off.", onTv = false), TvOutcome.Shown))
        val controller = SendController(link, this)
        controller.send(request)
        advanceUntilIdle()
        controller.retry()
        advanceUntilIdle()
        assertEquals(SendStage.Ended(TvOutcome.Shown), controller.progress.value?.stage)
        assertEquals(1, prepared)
    }

    @Test
    fun aPictureThatCannotBePreparedNeverReachesTheTv() = runTest {
        val link = ScriptedLink(mutableListOf())
        val controller = SendController(link, this)
        controller.send(SendRequest("Broken", null) { error("The museum's server did not send the picture.") })
        advanceUntilIdle()
        val expected = TvOutcome.Failed("The museum's server did not send the picture.", onTv = false)
        assertEquals(SendStage.Ended(expected), controller.progress.value?.stage)
        assertTrue(link.delivered.isEmpty())
    }

    @Test
    fun closingTheSheetLetsTheSendFinishAndAFailureOpensItAgain() = runTest {
        val link = ScriptedLink(mutableListOf(TvOutcome.Failed("The connection dropped.", onTv = false)))
        link.gate = CompletableDeferred()
        val controller = SendController(link, this)
        controller.send(request)
        testScheduler.runCurrent()
        controller.close()
        assertEquals(false, controller.progress.value?.open)
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(true, controller.progress.value?.open)
    }

    @Test
    fun aSecondPictureWaitsForTheUserNotTheFirst() = runTest {
        val link = ScriptedLink(mutableListOf(TvOutcome.Shown))
        link.gate = CompletableDeferred()
        val controller = SendController(link, this)
        controller.send(request)
        testScheduler.runCurrent()
        controller.close()
        controller.send(SendRequest("Another", null) { file })
        assertEquals("Olive Trees", controller.progress.value?.title)
        assertEquals(true, controller.progress.value?.open)
        link.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, link.delivered.size)
    }

    @Test
    fun cancellingStopsTheSendAndClosesTheSheet() = runTest {
        val link = ScriptedLink(mutableListOf(TvOutcome.Shown))
        link.gate = CompletableDeferred()
        val controller = SendController(link, this)
        controller.send(request)
        testScheduler.runCurrent()
        controller.cancel()
        advanceUntilIdle()
        assertNull(controller.progress.value)
        assertTrue(link.delivered.isEmpty())
    }
}
