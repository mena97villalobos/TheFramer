package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ImageSource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeptAdjustmentTest {
    private fun partOf(
        geometry: CropGeometry,
        state: CropState,
        colour: MarginColour = MarginColour.Sage,
    ): ExportedPart {
        val original = OriginalImage(
            source = ImageSource.Local("content://photos/1"),
            rawWidth = geometry.imageWidth,
            rawHeight = geometry.imageHeight,
            orientation = ExifOrientation.Normal,
        )
        val margin = if (geometry.margin > 0) geometry.painted(state, colour.argb) else null
        val rect = geometry.cropRect(state)
        return ExportedPart(PictureCrop(original, rect, margin = margin, state = state.takeIf { margin != null }))
    }

    @Test
    fun everyMarginIsReadBackFromWhereItWasPainted() {
        MarginWidth.entries.forEach { width ->
            MarginColour.entries.forEach { colour ->
                val portrait = CropGeometry(3000, 4000, margin = width.pixels)
                val whole = partOf(portrait, portrait.initial(), colour)
                assertEquals(FrameMargin(width, colour), whole.frameMargin)
                val even = partOf(portrait, portrait.justFilling(portrait.initial()), colour)
                assertEquals(FrameMargin(width, colour), even.frameMargin)
            }
        }
        val plain = CropGeometry(3000, 4000)
        assertNull(partOf(plain, plain.initial()).frameMargin)
    }

    @Test
    fun everyMarginOfAPictureOfAnyShapeIsReadBack() {
        listOf(3000 to 4000, 12000 to 2000).forEach { (width, height) ->
            val content = PixelRect(90, 90, width - 180, height - 180)
            MarginWidth.entries.forEach { margin ->
                val picture = CropGeometry(width, height, content, margin.pixels)
                listOf(picture.minZoom, picture.wholeZoom, picture.fillZoom).forEach { zoom ->
                    val part = partOf(picture, picture.clamp(picture.initial().copy(zoom = zoom)))
                    assertEquals(FrameMargin(margin, MarginColour.Sage), part.frameMargin, "$width x $height, $zoom")
                }
            }
        }
    }

    @Test
    fun aColourThisVersionDoesNotHaveIsKeptAsItIs() {
        val margin = PaintedMargin(PixelRect(320, 320, 3200, 1520), argb = 0xFF123456.toInt())
        val photo = CropGeometry(4000, 3000, margin = 320)
        val kept = partOf(photo, photo.initial()).copy(margin = margin).frameMargin
        assertEquals(FrameMargin(MarginWidth.Medium, MarginColour.Navy, 0xFF123456.toInt()), kept)
    }

    @Test
    fun theTurnsAreCountedFromHowThePictureOpens() {
        val photo = CropGeometry(4000, 3000)
        fun kept(orientation: ExifOrientation) =
            partOf(photo, photo.initial()).copy(orientation = orientation.code)
        assertEquals(0, kept(ExifOrientation.Normal).turnsFrom(ExifOrientation.Normal))
        assertEquals(1, kept(ExifOrientation.Rotate90).turnsFrom(ExifOrientation.Normal))
        assertEquals(3, kept(ExifOrientation.Rotate90).turnsFrom(ExifOrientation.Rotate180))
        assertEquals(2, kept(ExifOrientation.Transpose).turnsFrom(ExifOrientation.Transverse))
        // No number of turns makes a mirrored picture of one that is not.
        assertEquals(0, kept(ExifOrientation.Transpose).turnsFrom(ExifOrientation.Normal))
    }

    @Test
    fun theCropIsWhereItWas() {
        val random = Random(33)
        val widths = listOf(0) + MarginWidth.entries.map { it.pixels }
        repeat(20_000) {
            val picture = random.geometry(widths.random(random))
            val state = picture.clamp(random.crop(picture))
            // Through the text that is kept beside the file.
            val part = checkNotNull(ExportedPart.decode(partOf(picture, state).encode()))
            val back = part.cropIn(picture) ?: picture.initial()
            val name = "${picture.imageWidth} x ${picture.imageHeight}, ${picture.content}, ${picture.margin}"
            // The same file: the TV has it already.
            assertTrue(part.isSameAs(partOf(picture, back)), "$name: $state and $back")
        }
    }

    @Test
    fun aPictureNobodyMovedHasNoCropOfItsOwn() {
        (listOf(0) + MarginWidth.entries.map { it.pixels }).forEach { margin ->
            val content = PixelRect(left = 100, top = 80, width = 3840, height = 2820)
            val picture = CropGeometry(4000, 3000, content, margin)
            assertNull(partOf(picture, picture.initial()).cropIn(picture), "$margin")
        }
    }
}
