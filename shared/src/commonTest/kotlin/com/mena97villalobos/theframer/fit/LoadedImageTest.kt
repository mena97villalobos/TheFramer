package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/** A picture as it was opened: its border, and its smaller copies. */
class LoadedImageTest {
    private val original = OriginalImage(ImageSource.Local("content://1"), 4000, 3000, ExifOrientation.Normal)

    @Test
    fun theBorderAPictureWasPhotographedWithIsNotInItsMarginEither() {
        val onBlack = picture(400, 300) { x, y -> if (x in 20 until 380 && y in 20 until 280) paint() else backing() }
        val painting = LoadedImage(DrawnBitmap(onBlack), original)
        val content = painting.geometry.content
        assertNotEquals(PixelRect(0, 0, 4000, 3000), content)
        MarginWidth.entries.map(painting::geometryWith).forEach { assertEquals(content, it.cropRect(it.initial())) }
    }

    @Test
    fun aPhotoMadeForTheTvKeepsTheMarginItHas() {
        // What Save to Photos makes: a picture in a margin, chosen again from the album.
        val framed = picture(960, 540) { x, y -> if (x in 48 until 912 && y in 48 until 492) paint() else grey(219) }
        fun content(source: ImageSource, width: Int, height: Int): PixelRect {
            val original = OriginalImage(source, width, height, ExifOrientation.Normal)
            return LoadedImage(DrawnBitmap(framed), original).geometry.content
        }
        val photo = ImageSource.Local("content://1")
        assertEquals(WholePanel, content(photo, 3840, 2160))
        // Of any other size, and from a museum, it is a border like any other.
        assertNotEquals(PixelRect(0, 0, 4000, 2250), content(photo, 4000, 2250))
        val credit = ArtworkCredit("Skiffs", "Gustave Caillebotte", "1877", "NGA", "https://example.test/1", "CC0")
        assertNotEquals(WholePanel, content(ImageSource.Remote("https://example.test/a.jpg", credit), 3840, 2160))
    }

    @Test
    fun aPictureIsDrawnFromItsSmallestCopyWithEnoughPixels() {
        val copies = listOf(2048, 1024, 512, 256).map { plainBitmap(it, it * 3 / 4) }
        val image = LoadedImage(copies.first(), original, smaller = copies.drop(1))
        val drawnFrom = mapOf(5000 to 2048, 1025 to 2048, 1024 to 1024, 600 to 1024, 300 to 512, 256 to 256, 90 to 256)
        drawnFrom.forEach { (width, copy) ->
            assertSame(copies.single { it.width == copy }, image.copyFor(width), "$width pixels wide")
        }
    }
}
