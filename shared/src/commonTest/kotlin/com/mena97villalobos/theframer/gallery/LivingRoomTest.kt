package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LivingRoomTest {
    private fun isLeftOut(title: String) = testArtwork("1", title = title).isOfUndressedChildren

    @Test
    fun childrenBathingAreLeftOut() {
        assertTrue(isLeftOut("Boys Bathing"))
        assertTrue(isLeftOut("Children swimming in the Seine"))
        assertTrue(isLeftOut("Nude girl, standing"))
    }

    @Test
    fun everythingElseStays() {
        assertFalse(isLeftOut("The Child's Bath"))
        assertFalse(isLeftOut("The Large Bathers"))
        assertFalse(isLeftOut("Children Playing on the Beach"))
        assertFalse(isLeftOut("Bathing at Asnières"))
    }
}
