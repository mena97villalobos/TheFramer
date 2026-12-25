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
        val plan = planExport(crop, ExifOrientation.Rotate90, rawWidth = 4032, rawHeight = 3024)
        assertEquals(PixelRect(left = 1000, top = 0, width = 1701, height = 3024), plan.rawRect)
        assertEquals(1, plan.sampleSize)
    }

    @Test
    fun planSamplesLargeCropsButKeepsThemPanelWide() {
        val crop = PixelRect(0, 0, 16000, 9000)
        val plan = planExport(crop, ExifOrientation.Normal, 16000, 12000)
        assertEquals(4, plan.sampleSize)
        assertTrue(crop.width / plan.sampleSize >= FramePanel.WIDTH)
    }

    @Test
    fun aRegionFillsThePanelExactlyForEveryOrientation() {
        ExifOrientation.entries.forEach { orientation ->
            val regionWidth = if (orientation.swapsAxes) 1125 else 2000
            val regionHeight = if (orientation.swapsAxes) 2000 else 1125
            val m = sheetAffine(orientation, regionWidth, regionHeight, FramePanel.WIDTH, FramePanel.HEIGHT)
            val corners = listOf(
                m.map(0.0, 0.0),
                m.map(regionWidth.toDouble(), 0.0),
                m.map(0.0, regionHeight.toDouble()),
                m.map(regionWidth.toDouble(), regionHeight.toDouble()),
            )
            val xs = corners.map { it.first }
            val ys = corners.map { it.second }
            assertEquals(0.0, xs.reduce(::min), 1e-6, "$orientation left")
            assertEquals(FramePanel.WIDTH.toDouble(), xs.reduce(::max), 1e-6, "$orientation right")
            assertEquals(0.0, ys.reduce(::min), 1e-6, "$orientation top")
            assertEquals(FramePanel.HEIGHT.toDouble(), ys.reduce(::max), 1e-6, "$orientation bottom")
        }
    }

    @Test
    fun theOrientedTopLeftGoesToThePanelTopLeft() {
        // Rotate90: the raw bottom-left corner is the oriented top-left.
        val m = sheetAffine(ExifOrientation.Rotate90, 1125, 2000, FramePanel.WIDTH, FramePanel.HEIGHT)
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
