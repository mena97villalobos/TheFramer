package com.mena97villalobos.theframer.fit

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class MarginPaletteTest {
    private val paler = 0xFFF0EEEC.toInt()

    @Test
    fun theColoursAreThoseOfTheTvOnceItSaidSoAndStaySo() = runTest {
        val store = MemoryStore()
        val palette = MarginPalette(store, this)
        advanceUntilIdle()
        assertEquals(MarginColour.Polar.argb, palette.argbOf(MarginColour.Polar))

        palette.learn(mapOf("polar" to paler, "newcolour" to 1))
        advanceUntilIdle()
        assertEquals(paler, palette.argbOf(MarginColour.Polar))
        assertEquals(MarginColour.Navy.argb, palette.argbOf(MarginColour.Navy), "one the TV did not name")
        assertEquals(MarginColour.White.argb, palette.argbOf(MarginColour.White), "one the TV does not have")

        val later = MarginPalette(store, this)
        advanceUntilIdle()
        assertEquals(FrameMargin(MarginWidth.Thin, MarginColour.Polar, paler), later.current(polar))
    }

    private val polar = FrameMargin(MarginWidth.Thin, MarginColour.Polar)

    @Test
    fun whatTheTvSaysIsNewerThanWhatIsBeingRead() = runTest {
        val reading = CompletableDeferred<Unit>()
        val palette = MarginPalette(MemoryStore("""{"polar": 5}""", reading), this)
        palette.learn(mapOf("polar" to paler))
        reading.complete(Unit)
        advanceUntilIdle()
        assertEquals(paler, palette.argbOf(MarginColour.Polar))
    }

    @Test
    fun aStoreThatCannotBeReadCostsNothing() = runTest {
        val palette = MarginPalette(MemoryStore("{broken"), this)
        advanceUntilIdle()
        assertEquals(MarginColour.Polar.argb, palette.argbOf(MarginColour.Polar))
    }

    @Test
    fun aMarginKeepsTheColourItWasPaintedIn() {
        // Made in the colours of one TV, opened again when another one is connected.
        val kept = PaintedMargin(PixelRect(907, 320, 2026, 1520), paler)
        val part = ExportedPart(testCrop(kept))
        assertEquals(FrameMargin(MarginWidth.Medium, MarginColour.Polar, paler), part.frameMargin)
    }

    private fun testCrop(margin: PaintedMargin) = PictureCrop(
        original = openedPhoto().original,
        rect = PixelRect(0, 0, 4000, 3000),
        margin = margin,
    )

    @Test
    fun everyColourOfTheTvHasItsName() {
        val names = MarginColour.entries.mapNotNull { it.tvName }
        assertEquals(16, names.distinct().size)
        MarginColour.entries.forEach { assertEquals(it, MarginColour.closestTo(it.argb)) }
    }
}
