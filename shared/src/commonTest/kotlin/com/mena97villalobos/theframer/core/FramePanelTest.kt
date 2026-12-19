package com.mena97villalobos.theframer.core

import kotlin.test.Test
import kotlin.test.assertEquals

class FramePanelTest {
    @Test
    fun panelIsSixteenByNine() {
        assertEquals(FramePanel.WIDTH * 9, FramePanel.HEIGHT * 16)
    }
}
