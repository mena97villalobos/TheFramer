package com.mena97villalobos.theframer.fit

import androidx.compose.ui.graphics.toArgb
import com.mena97villalobos.theframer.core.ImageSource
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an app of another version has to recognise: the crops of 0.2.0 today, and what this one writes later. */
class KeptAcrossVersionsTest {
    @Test
    fun withoutAMarginEveryCropIsThatOf020() {
        var seed = 20L
        fun next(below: Int): Int {
            seed = (seed * 25_214_903_917 + 11) and 0xFFFFFFFFFFFF
            return ((seed ushr 17) % below).toInt()
        }
        var sum = 0L
        repeat(20_000) {
            val (width, height) = List(2) { 1 + next(9_000) }
            val (left, right) = List(2) { next(1 + width / 8) * next(2) }
            val (top, bottom) = List(2) { next(1 + height / 8) * next(2) }
            val content = PixelRect(left, top, width - left - right, height - top - bottom)
            val state = CropState(1 + next(900) / 100.0, next(width).toDouble(), next(height).toDouble())
            val geometry = CropGeometry(width, height, content)
            listOf(geometry.initial(), state).map(geometry::cropRect).forEach {
                sum = 31 * (31 * (31 * (31 * sum + it.left) + it.top) + it.width) + it.height
            }
        }
        // The number the code of version 0.2.0 gives. Another one means that pictures on the TV are sent there again.
        assertEquals(-1_314_672_928_599_621_917, sum)
    }

    @Test
    fun theMarginsAreAsTheNotesAndTheStoreKnowThem() {
        assertEquals("Thin 192, Medium 320, Wide 448", MarginWidth.entries.joinToString { "${it.name} ${it.pixels}" })
        val colours = MarginColour.entries.joinToString { colour ->
            "${colour.name} ${(colour.color.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')}"
        }
        assertEquals(
            "White ffffff, Polar e8e6e7, Warm e7e7df, Antique e0dbd2, Sand a49171, Grey 898886, Charcoal 222221, " +
                "Black 000000, Navy 27354a, SkyBlue 69c0d3, Turquoise 2e968d, Seafoam 5a6865, Sage aab08d, " +
                "Apricot efbc60, RedOrange db6742, Burgundy 62272e, Lavender b6abb1, Byzantine 885689",
            colours,
        )
    }

    @Test
    fun aNoteWithAMarginIsWrittenAsLaterVersionsHaveToReadIt() {
        val original = OriginalImage(ImageSource.Local("content://1"), 4000, 3000, ExifOrientation.Normal, bytes = 5)
        val margin = PaintedMargin(PixelRect(907, 320, 2026, 1520), MarginColour.Navy.color.toArgb())
        val state = CropState(zoom = 0.75, centerX = 2000.0, centerY = 1500.5)
        val crop = PictureCrop(original, PixelRect(0, 0, 4000, 3000), margin = margin, state = state)
        val written =
            """{"madeFrom":{"type":"com.mena97villalobos.theframer.core.ImageSource.Local","uri":"content://1"},""" +
                """"part":{"left":0,"top":0,"width":4000,"height":3000,"orientation":1,"rawWidth":4000,""" +
                """"rawHeight":3000,"bytes":5,"margin":{"place":{"left":907,"top":320,"width":2026,"height":1520},""" +
                """"argb":-14207670},"state":{"zoom":0.75,"centerX":2000.0,"centerY":1500.5}}}"""
        assertEquals(written, ExportNote(crop).encode())
        assertEquals(ExportNote(crop), ExportNote.decode(written))
    }
}
