package com.mena97villalobos.theframer.fit

import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExifOrientationTest {
    /** A raw image whose every pixel holds its own raw index, so any mix-up shows. */
    private class Grid(val width: Int, val height: Int, val pixels: IntArray) {
        operator fun get(x: Int, y: Int): Int = pixels[y * width + x]

        fun crop(rect: PixelRect): Grid = Grid(
            rect.width,
            rect.height,
            IntArray(rect.width * rect.height) { i -> this[rect.left + i % rect.width, rect.top + i / rect.width] },
        )
    }

    private fun rawGrid(width: Int, height: Int) = Grid(width, height, IntArray(width * height) { it })

    /** Orients [grid] by pushing every pixel centre through the orientation's affine transform. */
    private fun orient(grid: Grid, orientation: ExifOrientation): Grid {
        val w = orientation.orientedWidth(grid.width, grid.height)
        val h = orientation.orientedHeight(grid.width, grid.height)
        val m = orientation.rawToOrientedAffine(grid.width.toDouble(), grid.height.toDouble())
        val out = IntArray(w * h) { -1 }
        for (y in 0 until grid.height) {
            for (x in 0 until grid.width) {
                val cx = x + 0.5
                val cy = y + 0.5
                val (mx, my) = m.map(cx, cy)
                val ox = floor(mx).toInt()
                val oy = floor(my).toInt()
                out[oy * w + ox] = grid[x, y]
            }
        }
        return Grid(w, h, out)
    }

    @Test
    fun codesMapToOrientations() {
        assertEquals((1..8).toList(), ExifOrientation.entries.map { it.code })
        assertEquals(ExifOrientation.Rotate90, ExifOrientation.fromCode(6))
        assertEquals(ExifOrientation.Normal, ExifOrientation.fromCode(0))
        assertEquals(ExifOrientation.Normal, ExifOrientation.fromCode(99))
    }

    @Test
    fun affineMatchesTheExifDefinitionOnCorners() {
        // The raw top-left pixel ends up where the EXIF spec puts the 0th row and column.
        val raw = rawGrid(4, 3)
        val expectedTopLeftAt = mapOf(
            ExifOrientation.Normal to (0 to 0),
            ExifOrientation.FlipHorizontal to (3 to 0),
            ExifOrientation.Rotate180 to (3 to 2),
            ExifOrientation.FlipVertical to (0 to 2),
            ExifOrientation.Transpose to (0 to 0),
            ExifOrientation.Rotate90 to (2 to 0),
            ExifOrientation.Transverse to (2 to 3),
            ExifOrientation.Rotate270 to (0 to 3),
        )
        expectedTopLeftAt.forEach { (orientation, at) ->
            val oriented = orient(raw, orientation)
            assertEquals(0, oriented[at.first, at.second], "raw (0,0) for $orientation")
        }
    }

    @Test
    fun rotate90PutsTheBottomLeftAtTheTopLeft() {
        val oriented = orient(rawGrid(4, 3), ExifOrientation.Rotate90)
        assertEquals(3, oriented.width)
        assertEquals(4, oriented.height)
        // Raw row 2 (bottom), column 0 becomes the oriented top-left.
        assertEquals(2 * 4 + 0, oriented[0, 0])
    }

    @Test
    fun croppingTheOrientedImageEqualsOrientingTheRawCrop() {
        val raw = rawGrid(7, 5)
        ExifOrientation.entries.forEach { orientation ->
            val oriented = orient(raw, orientation)
            val rects = listOf(
                PixelRect(0, 0, oriented.width, oriented.height),
                PixelRect(1, 2, 2, 1),
                PixelRect(0, 1, 3, 2),
                PixelRect(oriented.width - 2, oriented.height - 3, 2, 3),
            )
            rects.forEach { rect ->
                val rawRect = orientation.orientedToRaw(rect, raw.width, raw.height)
                assertEquals(rect.width * rect.height, rawRect.width * rawRect.height)
                val expected = oriented.crop(rect)
                val actual = orient(raw.crop(rawRect), orientation)
                assertEquals(expected.width, actual.width, "$orientation $rect width")
                assertEquals(expected.height, actual.height, "$orientation $rect height")
                assertEquals(expected.pixels.toList(), actual.pixels.toList(), "$orientation $rect pixels")
            }
        }
    }

    @Test
    fun turningRightIsTheSameBeforeAndAfterTheExifTurn() {
        val raw = rawGrid(7, 5)
        ExifOrientation.entries.forEach { orientation ->
            val upright = orient(raw, orientation)
            val turned = orient(raw, orientation.turnedRight())
            assertEquals(upright.height, turned.width, "$orientation")
            assertEquals(upright.width, turned.height, "$orientation")
            for (y in 0 until upright.height) {
                for (x in 0 until upright.width) {
                    // A quarter to the right takes the top row to the right-hand column.
                    assertEquals(upright[x, y], turned[upright.height - 1 - y, x], "$orientation $x,$y")
                }
            }
            assertEquals(orientation, orientation.turnedRight().turnedRight().turnedRight().turnedRight())
        }
    }

    @Test
    fun rawRectStaysInsideTheRawImage() {
        val rawWidth = 4032
        val rawHeight = 3024
        ExifOrientation.entries.forEach { orientation ->
            val geometry = CropGeometry(
                orientation.orientedWidth(rawWidth, rawHeight),
                orientation.orientedHeight(rawWidth, rawHeight),
            )
            val state = geometry.pan(CropState(3.0, 0.0, 0.0), 0.0, 0.0, 1080.0)
            val rawRect = orientation.orientedToRaw(geometry.cropRect(state), rawWidth, rawHeight)
            assertTrue(rawRect.left >= 0 && rawRect.top >= 0, "$orientation $rawRect")
            assertTrue(rawRect.right <= rawWidth && rawRect.bottom <= rawHeight, "$orientation $rawRect")
        }
    }

    @Test
    fun rotationsSwapTheOrientedSize() {
        assertEquals(3024, ExifOrientation.Rotate90.orientedWidth(4032, 3024))
        assertEquals(4032, ExifOrientation.Rotate270.orientedHeight(4032, 3024))
        assertEquals(4032, ExifOrientation.FlipVertical.orientedWidth(4032, 3024))
    }
}
