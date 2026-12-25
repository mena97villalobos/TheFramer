package com.mena97villalobos.theframer.gallery

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LowWindowTest {
    @Test
    fun aPhoneOnItsSideHasNoHeightForRowsOfControls() {
        assertTrue(isLowWindow(width = 824.dp, height = 384.dp))
        assertTrue(isLowWindow(width = 640.dp, height = 360.dp))
    }

    @Test
    fun aPhoneHeldUprightAndATabletHaveIt() {
        assertFalse(isLowWindow(width = 384.dp, height = 824.dp))
        assertFalse(isLowWindow(width = 1280.dp, height = 800.dp))
    }

    @Test
    fun halfOfASplitScreenIsLowButTooNarrowForOneRow() {
        assertFalse(isLowWindow(width = 384.dp, height = 400.dp))
    }
}
