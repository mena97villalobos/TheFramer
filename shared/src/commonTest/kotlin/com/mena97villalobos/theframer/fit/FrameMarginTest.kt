package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mena97villalobos.designsystem.theme.contrastRatio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FrameMarginTest {
    @Test
    fun everyColourIsOpaqueAndHasANameOfItsOwn() {
        assertTrue(MarginColour.entries.all { it.color.alpha == 1f })
        assertEquals(MarginColour.entries.size, MarginColour.entries.map { it.label }.distinct().size)
        assertEquals(MarginColour.entries.size, MarginColour.entries.map { it.color }.distinct().size)
    }

    @Test
    fun aTurnOfTheColourWheelIsWrittenAsTheTvGivesIt() {
        assertEquals(0xFFE8E6E7.toInt(), MarginColour.Polar.color.toArgb())
        assertEquals(0xFF27354A.toInt(), MarginColour.Navy.color.toArgb())
    }

    @Test
    fun theCutEdgeCanBeSeenOnEveryColourAndNeverStandsOut() {
        MarginColour.entries.forEach { colour ->
            val contrast = contrastRatio(Color(cutEdge(colour.color.toArgb())), colour.color)
            assertTrue(contrast in 1.12f..1.9f, "${colour.label}: $contrast")
        }
        // Darker on a light margin, lighter on a dark one.
        assertEquals(Color(217, 217, 217).toArgb(), cutEdge(MarginColour.White.color.toArgb()))
        assertEquals(Color(38, 38, 38).toArgb(), cutEdge(MarginColour.Black.color.toArgb()))
    }

    @Test
    fun theMarginIsPaintedOverAllOfThePanelAndItsEdgeAroundThePicture() {
        val margin = PaintedMargin(PixelRect(906, 320, 2028, 1520), MarginColour.Navy.color.toArgb())
        val (ground, edge) = margin.layers
        assertEquals(PanelLayer(PixelRect(0, 0, 3840, 2160), margin.argb), ground)
        assertEquals(PixelRect(898, 312, 2044, 1536), edge.part)
    }

    @Test
    fun theNarrowestMarginHasRoomForItsEdge() {
        MarginWidth.entries.forEach { width ->
            val opening = CropGeometry(4000, 3000, margin = width.pixels).opening
            val edge = PaintedMargin(opening, argb = -1).layers.last().part
            assertTrue(edge.left > 0 && edge.top > 0 && edge.right < 3840 && edge.bottom < 2160, "$width: $edge")
        }
    }
}
