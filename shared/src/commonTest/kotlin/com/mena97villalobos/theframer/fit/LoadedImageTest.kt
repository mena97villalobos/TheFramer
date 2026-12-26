package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ImageSource
import kotlin.test.Test
import kotlin.test.assertSame

/** A picture as it was opened: its smaller copies. */
class LoadedImageTest {
    private val original = OriginalImage(ImageSource.Local("content://1"), 4000, 3000, ExifOrientation.Normal)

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
