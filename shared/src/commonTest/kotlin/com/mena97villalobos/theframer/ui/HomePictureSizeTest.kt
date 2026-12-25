package com.mena97villalobos.theframer.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class HomePictureSizeTest {
    @Test
    fun thePictureTakesTheHeightTheTextLeaves() {
        assertEquals(1_600, pictureWidth(pane = 2_000, height = 900))
    }

    @Test
    fun itIsNeverWiderThanItsPane() {
        assertEquals(1_000, pictureWidth(pane = 1_000, height = 900))
    }

    @Test
    fun withoutRoomItStaysAPictureAndThePaneScrolls() {
        assertEquals(400, pictureWidth(pane = 1_200, height = 100))
        assertEquals(400, pictureWidth(pane = 1_200, height = -300))
    }
}
