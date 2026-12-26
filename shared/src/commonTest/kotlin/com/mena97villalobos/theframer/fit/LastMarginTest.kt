package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.TextStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A store in memory. [reading] holds the first read up; every write, counted from 1, does [writing] first. */
internal class MemoryStore(
    var text: String? = null,
    private val reading: CompletableDeferred<Unit> = CompletableDeferred(Unit),
    private val writing: suspend (Int) -> Unit = {},
) : TextStore {
    private var writes = 0

    override suspend fun read(): String? = text.also { reading.await() }

    override suspend fun write(text: String) {
        writing(++writes)
        this.text = text
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LastMarginTest {
    private val first = FrameMargin(MarginWidth.Medium, MarginColour.Antique)
    private val sage = FrameMargin(MarginWidth.Wide, MarginColour.Sage)

    @Test
    fun theLastMarginIsThereAfterARestart() = runTest {
        val store = MemoryStore()
        val before = LastMargin(store, this)
        assertEquals(first, before.margin)
        before.keep(sage)
        assertEquals(sage, before.margin)
        advanceUntilIdle()
        val after = LastMargin(store, this)
        advanceUntilIdle()
        assertEquals(sage, after.margin)
    }

    @Test
    fun aChoiceMadeBeforeTheFileWasReadCounts() = runTest {
        val reading = CompletableDeferred<Unit>()
        val store = MemoryStore(text = """{"width":"Thin","colour":"Navy"}""", reading = reading)
        val last = LastMargin(store, this)
        advanceUntilIdle()
        last.keep(sage)
        reading.complete(Unit)
        advanceUntilIdle()
        assertEquals(sage, last.margin)
        assertEquals("""{"width":"Wide","colour":"Sage"}""", store.text)
    }

    @Test
    fun ofTwoQuickTapsTheSecondIsKept() = runTest {
        val slow = CompletableDeferred<Unit>()
        val store = MemoryStore(writing = { write -> if (write == 1) slow.await() })
        val last = LastMargin(store, this)
        last.keep(FrameMargin(sage.width, MarginColour.Black))
        // Its write is under way before the second tap.
        runCurrent()
        last.keep(sage)
        runCurrent()
        slow.complete(Unit)
        advanceUntilIdle()
        assertEquals("""{"width":"Wide","colour":"Sage"}""", store.text)
    }

    @Test
    fun aPhoneWithoutRoomStillOffersTheChoice() = runTest {
        val last = LastMargin(MemoryStore(writing = { error("No space left on device") }), this)
        last.keep(sage)
        advanceUntilIdle()
        assertEquals(sage, last.margin)
    }

    @Test
    fun theMarginThatIsTakenOffIsTheOneTheNextTapGives() = runTest {
        val last = LastMargin(MemoryStore(), this)
        // Another picture had this one, and then a kept picture opened in a margin of its own.
        last.keep(gets = FrameMargin(MarginWidth.Thin, MarginColour.Navy), had = null)
        last.keep(gets = null, had = sage)
        assertEquals(sage, last.margin)
        last.keep(gets = null, had = null)
        assertEquals(sage, last.margin)
        last.keep(gets = first, had = sage)
        assertEquals(first, last.margin)
    }

    @Test
    fun aFileThatCannotBeReadIsTheFirstMarginAgain() = runTest {
        listOf("""{"width":"Enormous","colour":"Navy"}""", "", "[").forEach { text ->
            val last = LastMargin(MemoryStore(text), this)
            advanceUntilIdle()
            assertEquals(first, last.margin, text)
        }
    }
}
