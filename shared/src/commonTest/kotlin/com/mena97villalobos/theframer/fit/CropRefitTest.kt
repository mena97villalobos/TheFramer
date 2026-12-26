package com.mena97villalobos.theframer.fit

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CropRefitTest {
    private val widths = listOf(0) + MarginWidth.entries.map { it.pixels }

    private fun photo(margin: Int) = CropGeometry(4000, 3000, margin = margin)

    @Test
    fun aWholePictureStaysWholeInAnotherMargin() {
        val thin = photo(MarginWidth.Thin.pixels)
        val wide = photo(MarginWidth.Wide.pixels)
        assertEquals(wide.initial(), wide.refit(thin.initial(), from = thin))
        // Without a margin there is no such thing, so it becomes what every picture starts with.
        assertEquals(photo(0).initial(), photo(0).refit(thin.initial(), from = thin))
    }

    @Test
    fun evenMarginsStayEven() {
        val thin = photo(MarginWidth.Thin.pixels)
        val wide = photo(MarginWidth.Wide.pixels)
        val even = wide.refit(thin.justFilling(thin.initial()), from = thin)
        assertEquals(wide.opening, wide.place(even))
        assertEquals(wide.fillZoom, even.zoom, 1e-12)
    }

    @Test
    fun aPartChosenWithoutAMarginIsWhatTheMarginGoesAround() {
        val plain = photo(0)
        val medium = photo(MarginWidth.Medium.pixels)
        val closeUp = CropState(zoom = 2.5, centerX = 1200.0, centerY = 900.0)
        val framed = medium.refit(closeUp, from = plain)
        assertEquals(medium.opening, medium.place(framed))
        assertEquals(plain.cropRect(closeUp).width, medium.cropRect(framed).width)
    }

    @Test
    fun aCropDraggedToTheTopKeepsTheTop() {
        val plain = CropGeometry(3000, 4000)
        val top = plain.pan(plain.initial(), dx = 0.0, dy = 1e6, openingWidth = 1000.0)
        MarginWidth.entries.forEach { width ->
            val geometry = CropGeometry(3000, 4000, margin = width.pixels)
            assertEquals(0, geometry.cropRect(geometry.refit(top, from = plain)).top, "$width")
        }
    }

    @Test
    fun aDragThatWasNotQuiteLevelCutsNoSideMoreThanTheOther() {
        // All rows of this picture show without a margin, but for rounding: there is no way up or down to go.
        val plain = CropGeometry(2560, 1352)
        val dragged = plain.pan(plain.initial(), dx = 40.0, dy = 4.0, openingWidth = 1000.0)
        MarginWidth.entries.forEach { width ->
            val framed = CropGeometry(2560, 1352, margin = width.pixels)
            val rect = framed.cropRect(framed.refit(dragged, from = plain))
            assertTrue(abs(rect.top - (1352 - rect.bottom)) <= 1, "$width: $rect")
        }
    }

    /** How much of its way over [length] pixels from [start] a crop of [size] has gone; null with nowhere to go. */
    private fun gone(center: Double, size: Double, start: Int, length: Int): Double? =
        if (length - size > 1e-3) ((center - size / 2 - start) / (length - size)).coerceIn(0.0, 1.0) else null

    private fun CropGeometry.across(state: CropState): Double? =
        gone(state.centerX, cropWidth(state), content.left, content.width)

    private fun CropGeometry.down(state: CropState): Double? =
        gone(state.centerY, cropHeight(state), content.top, content.height)

    private fun CropGeometry.at(zoom: Double) = clamp(initial().copy(zoom = zoom))

    @Test
    fun aCropKeepsItsPlaceAndItsSizeInEveryOtherMargin() {
        val random = Random(11)
        repeat(20_000) {
            val from = random.geometry(widths.random(random))
            val other = (widths - from.margin).random(random)
            val to = CropGeometry(from.imageWidth, from.imageHeight, from.content, other)
            val name = "${from.imageWidth} x ${from.imageHeight}, ${from.content}, ${from.margin} to $other"
            val made = from.clamp(random.crop(from))
            if (!from.showsWhole(made)) {
                val shown = to.refit(made, from)
                to.across(shown)?.let { assertEquals(from.across(made) ?: 0.5, it, 1e-6, "$name: across") }
                to.down(shown)?.let { assertEquals(from.down(made) ?: 0.5, it, 1e-6, "$name: down") }
                if (from.margin == 0 || made.zoom >= from.fillZoom) {
                    val asClose = minOf(to.maxZoom, to.fillZoom * made.zoom / from.fillZoom)
                    assertEquals(asClose, shown.zoom, 1e-9 * asClose, "$name: as close up")
                }
            }
            if (from.margin > 0 && to.margin > 0) assertAnchorsMeet(name, from, to)
        }
    }

    /** All the way out stays all the way out, and half way from whole to even stays half way. */
    private fun assertAnchorsMeet(name: String, from: CropGeometry, to: CropGeometry) {
        val out = to.refit(from.at(from.minZoom), from)
        assertEquals(to.minZoom, out.zoom, 1e-9 * to.minZoom, "$name: all the way out")
        val half = from.at(sqrt(from.wholeZoom * from.fillZoom))
        if (from.showsWhole(half)) return
        assertEquals(sqrt(to.wholeZoom * to.fillZoom), to.refit(half, from).zoom, 1e-9 * to.fillZoom, "$name: half way")
    }

    @Test
    fun whateverWasMadeItsLookSurvivesAnotherMargin() {
        val random = Random(7)
        repeat(20_000) {
            val seed = random.nextInt()
            val from = Random(seed).geometry(widths.random(random))
            val to = CropGeometry(from.imageWidth, from.imageHeight, from.content, widths.random(random))
            val made = from.clamp(random.crop(from))
            val shown = to.refit(made, from)
            val name = "${from.imageWidth} x ${from.imageHeight}, ${from.content}, ${from.margin} to ${to.margin}"
            assertEquals(shown, to.clamp(shown), "$name is a crop of the other margin")
            assertEquals(made, from.refit(made, from), "$name: its own margin shows it as it was made")
            assertEquals(to.initial(), to.refit(from.initial(), from), "$name: untouched stays untouched")
            val even = from.justFilling(made)
            if (!from.showsWhole(even)) assertTrue(to.fillsOpening(to.refit(even, from)), "$name: even stays even")
        }
    }
}
