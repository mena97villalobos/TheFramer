package com.mena97villalobos.theframer.tv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TvLibraryLabelsTest {
    @Test
    fun sentLabelReadsTheTvsImageDate() {
        assertEquals("Sent 2026-12-19 12:05", sentLabel("2026:12:19 12:05:33"))
    }

    @Test
    fun sentLabelIsNullWithoutADate() {
        assertNull(sentLabel(null))
        assertNull(sentLabel(""))
        assertNull(sentLabel("yesterday"))
    }
}
