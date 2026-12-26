package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.PictureProblem
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ExportPlanTest {
    @Test
    fun planMapsTheCropToRawPixelsAndPicksTheSampleFromTheOrientedWidth() {
        // A portrait phone photo stored sideways: raw 4032 x 3024, shown 3024 x 4032.
        val crop = PixelRect(left = 0, top = 1000, width = 3024, height = 1701)
        val plan = planExport(crop, ExifOrientation.Rotate90, rawWidth = 4032, rawHeight = 3024, FramePanel.WIDTH)
        assertEquals(PixelRect(left = 1000, top = 0, width = 1701, height = 3024), plan.rawRect)
        assertEquals(1, plan.sampleSize)
    }

    @Test
    fun planSamplesLargeCropsButKeepsThemPanelWide() {
        val crop = PixelRect(0, 0, 16000, 9000)
        val plan = planExport(crop, ExifOrientation.Normal, 16000, 12000, FramePanel.WIDTH)
        assertEquals(4, plan.sampleSize)
        assertTrue(crop.width / plan.sampleSize >= FramePanel.WIDTH)
    }

    @Test
    fun aTallScrollInItsMarginIsNotDecodedAtTheWidthOfThePanel() {
        val scroll = CropGeometry(5000, 20000, margin = MarginWidth.Medium.pixels)
        val whole = scroll.initial()
        val width = scroll.place(whole).width
        assertEquals(380, width)
        val plan = planExport(scroll.cropRect(whole), ExifOrientation.Normal, 5000, 20000, width)
        // 625 by 2500 pixels. For the whole panel it would be all 100 million.
        assertEquals(8, plan.sampleSize)
    }

    @Test
    fun aRegionFillsThePanelExactlyForEveryOrientation() {
        assertFills(WholePanel, landscape = PixelRect(0, 0, 2000, 1125))
    }

    @Test
    fun aRegionFillsItsPlaceInAMarginForEveryOrientation() {
        val place = PixelRect(left = 907, top = 320, width = 2026, height = 1520)
        assertFills(place, landscape = PixelRect(0, 0, 2000, 1500))
    }

    private fun assertFills(place: PixelRect, landscape: PixelRect) {
        ExifOrientation.entries.forEach { orientation ->
            val regionWidth = if (orientation.swapsAxes) landscape.height else landscape.width
            val regionHeight = if (orientation.swapsAxes) landscape.width else landscape.height
            val m = placeAffine(orientation, regionWidth, regionHeight, place)
            val corners = listOf(
                m.map(0.0, 0.0),
                m.map(regionWidth.toDouble(), 0.0),
                m.map(0.0, regionHeight.toDouble()),
                m.map(regionWidth.toDouble(), regionHeight.toDouble()),
            )
            val xs = corners.map { it.first }
            val ys = corners.map { it.second }
            assertEquals(place.left.toDouble(), xs.reduce(::min), 1e-6, "$orientation left")
            assertEquals(place.right.toDouble(), xs.reduce(::max), 1e-6, "$orientation right")
            assertEquals(place.top.toDouble(), ys.reduce(::min), 1e-6, "$orientation top")
            assertEquals(place.bottom.toDouble(), ys.reduce(::max), 1e-6, "$orientation bottom")
        }
    }

    @Test
    fun theOrientedTopLeftGoesToThePanelTopLeft() {
        // Rotate90: the raw bottom-left corner is the oriented top-left.
        val m = placeAffine(ExifOrientation.Rotate90, 1125, 2000, WholePanel)
        val (x, y) = m.map(0.0, 2000.0)
        assertEquals(0.0, x, 1e-6)
        assertEquals(0.0, y, 1e-6)
    }

    @Test
    fun aFailureLeavesWithASentenceForTheUser() {
        val raw = assertFailsWith<PictureProblem> { explaining("Try again.") { error("/data/exports: EACCES") } }
        assertEquals("Try again.", raw.message)
        val said = assertFailsWith<PictureProblem> {
            explaining("Try again.") { throw PictureProblem("The phone has no room for the picture.") }
        }
        assertEquals("The phone has no room for the picture.", said.message)
        assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
            explaining("Try again.") { throw kotlin.coroutines.cancellation.CancellationException("stop") }
        }
    }

    @Test
    fun catchingFailureKeepsErrorsAndRethrowsCancellation() {
        val failed = catchingFailure { error("boom") }
        assertEquals("boom", failed.exceptionOrNull()?.message)
        assertEquals(3, catchingFailure { 3 }.getOrNull())
        assertFailsWith<kotlin.coroutines.cancellation.CancellationException> {
            catchingFailure { throw kotlin.coroutines.cancellation.CancellationException("stop") }
        }
    }
}
