package com.mena97villalobos.theframer.kit

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.mena97villalobos.theframer.fit.PixelGrid
import com.mena97villalobos.theframer.fit.PixelRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TvCropTest {
    /** Stripes on black: the canvas is [canvas], everything around it is the museum's background. */
    private fun photographed(width: Int, height: Int, canvas: PixelRect) = PixelGrid(width, height) { part ->
        IntArray(part.width * part.height) { index ->
            val x = part.left + index % part.width
            val y = part.top + index / part.width
            val onCanvas = x in canvas.left until canvas.right && y in canvas.top until canvas.bottom
            if (onCanvas) 0x646464 + (x * 7 + y * 13) % 90 * 0x010101 else 0
        }
    }

    @Test
    fun knowsHowMuchOfAPictureTheTvShows() {
        assertEquals(100, tvCrop(1600, 900).percent)
        assertEquals(75, tvCrop(1200, 900).percent)
        assertEquals(56, tvCrop(1000, 1000).percent)
        assertEquals(45, tvCrop(800, 1000).percent)
        // A panorama loses its sides.
        assertEquals(59, tvCrop(3000, 1000).percent)
    }

    @Test
    fun theBlackAroundACanvasIsNotPartOfWhatTheTvShows() {
        val canvas = PixelRect(40, 0, 1120, 900)
        val crop = tvCrop(photographed(1200, 900, canvas))
        assertTrue(crop.left * 1200 >= canvas.left && (crop.left + crop.width) * 1200 <= canvas.right, "$crop")
        assertTrue(crop.percent < tvCrop(1200, 900).percent)
    }

    @Test
    fun aSmallCopyGivesTheSameCropAsALargeOne() {
        val large = tvCrop(photographed(1200, 900, PixelRect(60, 0, 1080, 900)))
        val small = tvCrop(photographed(400, 300, PixelRect(20, 0, 360, 300)))
        assertEquals(large.width, small.width, absoluteTolerance = 0.02f)
        assertEquals(large.left, small.left, absoluteTolerance = 0.02f)
    }

    @Test
    fun thePartFillsTheSpaceAndNothingElseShowsInIt() {
        val crop = tvCrop(1200, 900, content = PixelRect(100, 0, 1000, 900))
        val space = Size(1080f, 607.5f)
        val factor = crop.scale.computeScaleFactor(Size(1200f, 900f), space)
        assertEquals(1000f * factor.scaleX, space.width, absoluteTolerance = 1f)
        assertEquals(factor.scaleX, factor.scaleY, absoluteTolerance = 0.01f)
        val drawn = IntSize((1200 * factor.scaleX).toInt(), (900 * factor.scaleY).toInt())
        val place = crop.alignment.align(drawn, IntSize(1080, 607), LayoutDirection.Ltr)
        assertEquals(-100 * factor.scaleX, place.x.toFloat(), absoluteTolerance = 1f)
        assertTrue(place.y < 0)
    }
}
