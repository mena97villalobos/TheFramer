package com.mena97villalobos.theframer.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val copyOfA = ImageSource.Local("file:///cache/shared-pictures/a")
private val copyOfB = ImageSource.Local("file:///cache/shared-pictures/b")

@OptIn(ExperimentalCoroutinesApi::class)
class ShareInboxTest {
    @Test
    fun aPictureArrivesOnceItsCopyIsMadeAndIsGoneOnceTaken() = runTest {
        val inbox = ShareInbox(this)
        val copied = CompletableDeferred<Unit>()
        inbox.receive {
            copied.await()
            copyOfA
        }
        runCurrent()
        assertEquals(SharedPicture.Arriving, inbox.latest.value)
        copied.complete(Unit)
        advanceUntilIdle()
        assertEquals(SharedPicture.Arrived(copyOfA), inbox.latest.value)
        inbox.clear()
        assertNull(inbox.latest.value)
    }

    @Test
    fun aNewerShareTakesThePlaceOfOneStillArriving() = runTest {
        val inbox = ShareInbox(this)
        val slow = CompletableDeferred<Unit>()
        inbox.receive {
            slow.await()
            copyOfA
        }
        runCurrent()
        inbox.receive { copyOfB }
        slow.complete(Unit)
        advanceUntilIdle()
        assertEquals(SharedPicture.Arrived(copyOfB), inbox.latest.value)
    }

    @Test
    fun givingUpOnASlowPictureOpensNothingLater() = runTest {
        val inbox = ShareInbox(this)
        val slow = CompletableDeferred<Unit>()
        inbox.receive {
            slow.await()
            copyOfA
        }
        runCurrent()
        inbox.clear()
        slow.complete(Unit)
        advanceUntilIdle()
        assertNull(inbox.latest.value)
    }

    @Test
    fun aPictureThatWasGivenUpFailsWithoutAWord() = runTest {
        val inbox = ShareInbox(this)
        inbox.receive { failsWhenGivenUp() }
        runCurrent()
        inbox.clear()
        advanceUntilIdle()
        assertNull(inbox.latest.value)
    }

    @Test
    fun aPictureThatWasGivenUpDoesNotSpeakOverTheNextOne() = runTest {
        val inbox = ShareInbox(this)
        val copied = CompletableDeferred<Unit>()
        inbox.receive { failsWhenGivenUp() }
        runCurrent()
        inbox.receive {
            copied.await()
            copyOfB
        }
        runCurrent()
        assertEquals(SharedPicture.Arriving, inbox.latest.value)
        copied.complete(Unit)
        advanceUntilIdle()
        assertEquals(SharedPicture.Arrived(copyOfB), inbox.latest.value)
    }

    /** What a copy on another thread does: it ends with its own failure, not with the cancellation. */
    private suspend fun failsWhenGivenUp(): Nothing = try {
        awaitCancellation()
    } catch (_: CancellationException) {
        error("Software caused connection abort")
    }

    @Test
    fun whatIsNoPictureIsRefusedInItsOwnWordsAndATechnicalFailureIsNot() = runTest {
        val inbox = ShareInbox(this)
        inbox.receive { throw PictureProblem("TheFramer can only open pictures.") }
        advanceUntilIdle()
        assertEquals(SharedPicture.Refused("TheFramer can only open pictures."), inbox.latest.value)

        inbox.receive { error("Permission Denial: reading com.example.Provider") }
        advanceUntilIdle()
        val inPlainWords = SharedPicture.Refused("The picture could not be opened. Try sharing it again.")
        assertEquals(inPlainWords, inbox.latest.value)
    }
}
