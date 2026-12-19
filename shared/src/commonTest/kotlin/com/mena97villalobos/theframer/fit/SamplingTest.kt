package com.mena97villalobos.theframer.fit

import kotlin.test.Test
import kotlin.test.assertEquals

class SamplingTest {
    @Test
    fun previewSampleKeepsTheLongSideAtLeastTheTarget() {
        assertEquals(1, largestSampleSizeKeeping(1000, PREVIEW_LONG_SIDE))
        assertEquals(1, largestSampleSizeKeeping(2048, PREVIEW_LONG_SIDE))
        assertEquals(1, largestSampleSizeKeeping(4095, PREVIEW_LONG_SIDE))
        assertEquals(2, largestSampleSizeKeeping(4096, PREVIEW_LONG_SIDE))
        assertEquals(4, largestSampleSizeKeeping(12000, PREVIEW_LONG_SIDE))
    }

    @Test
    fun exportSampleKeepsTheCropAtLeastPanelWide() {
        assertEquals(1, largestSampleSizeKeeping(3000, 3840))
        assertEquals(1, largestSampleSizeKeeping(7679, 3840))
        assertEquals(2, largestSampleSizeKeeping(7680, 3840))
        assertEquals(4, largestSampleSizeKeeping(16000, 3840))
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
