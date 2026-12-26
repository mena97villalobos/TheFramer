package com.mena97villalobos.theframer.fit

import kotlin.test.Test
import kotlin.test.assertEquals

class SamplingTest {
    @Test
    fun thePreviewIsSizedByTheCropNotByTheLongSide() {
        // A photo keeps its size on the phone, a panorama its height: 2048 across the 16:9 part of both.
        assertEquals(2048.0 / 4000, previewScale(4000, 3000))
        assertEquals(2048.0 / 3000, previewScale(3000, 4000))
        assertEquals(2048.0 / (2000 * 16.0 / 9), previewScale(12000, 2000), 1e-9)
        assertEquals(1.0, previewScale(1500, 1000))
    }

    @Test
    fun aVeryLongPanoramaIsHeldToThePixelLimit() {
        val scale = previewScale(40000, 2000)
        assertEquals(PREVIEW_MAX_PIXELS.toDouble(), 40000 * scale * 2000 * scale, 1.0)
    }

    @Test
    fun samplingKeepsTheLongSideAtLeastTheTarget() {
        assertEquals(1, largestSampleSizeKeeping(1000, 2048))
        assertEquals(1, largestSampleSizeKeeping(2048, 2048))
        assertEquals(1, largestSampleSizeKeeping(4095, 2048))
        assertEquals(2, largestSampleSizeKeeping(4096, 2048))
        assertEquals(4, largestSampleSizeKeeping(12000, 2048))
    }

    @Test
    fun exportSampleKeepsTheCropAtLeastPanelWide() {
        assertEquals(1, largestSampleSizeKeeping(3000, 3840))
        assertEquals(1, largestSampleSizeKeeping(7679, 3840))
        assertEquals(2, largestSampleSizeKeeping(7680, 3840))
        assertEquals(4, largestSampleSizeKeeping(16000, 3840))
    }

    @Test
    fun onlyFilesTheDecoderMakesSmallerEvenlyAreLeftToIt() {
        val photo = 3000L * 4000
        assertEquals(2, sampleSizeFor("image/jpeg", wanted = 2, pixels = photo))
        assertEquals(2, sampleSizeFor("image/webp", wanted = 2, pixels = photo))
        // Of these it would keep every second row and column alone.
        listOf("image/png", "image/gif", "image/bmp", "image/heic", null).forEach { type ->
            assertEquals(1, sampleSizeFor(type, wanted = 2, pixels = photo), "$type")
        }
    }

    @Test
    fun aHugeFileIsDecodedAsLargeAsTheMemoryAllowsAndNeverSmallerThanNeeded() {
        // Four panels are 33 million pixels, which is what a crop for the whole panel comes to at the most.
        assertEquals(1, sampleSizeFor("image/png", wanted = 8, pixels = 33_177_600))
        assertEquals(2, sampleSizeFor("image/png", wanted = 8, pixels = 7_776L * 11_580))
        assertEquals(4, sampleSizeFor("image/png", wanted = 8, pixels = 20_000L * 20_000))
        assertEquals(2, sampleSizeFor("image/png", wanted = 2, pixels = 20_000L * 20_000))
        assertEquals(1, sampleSizeFor("image/png", wanted = 1, pixels = 20_000L * 20_000))
    }

    @Test
    fun fileSizesReadLikeAPerson() {
        assertEquals("0 B", formatFileSize(0))
        assertEquals("1023 B", formatFileSize(1023))
        assertEquals("1.0 KB", formatFileSize(1024))
        assertEquals("1.5 KB", formatFileSize(1536))
        assertEquals("2.4 MB", formatFileSize(2_516_582))
        assertEquals("10.0 MB", formatFileSize(10L * 1024 * 1024))
    }
}
