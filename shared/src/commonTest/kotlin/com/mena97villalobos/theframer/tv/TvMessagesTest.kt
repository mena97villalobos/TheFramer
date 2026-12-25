package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FULL = "The TV is full. Delete some pictures there, then send this one again."

class TvMessagesTest {
    private fun refusal(code: String) = FrameTvException.TvError("send_image", code)

    @Test
    fun aRefusalSaysWhatHelps() {
        assertEquals(FULL, refusal("-11").userMessage())
        assertEquals(FULL, refusal("-14").userMessage())
        assertEquals("The TV is busy. Try again in a moment.", refusal(" -10 ").userMessage())
        assertEquals("That picture is no longer on the TV.", refusal("-4").userMessage())
        assertEquals(
            "The TV does not allow it yet. Open art mode on the TV and accept its terms, then try again.",
            refusal("-2").userMessage(),
        )
        assertEquals("The TV could not do that. Try again.", refusal("-7").userMessage())
    }

    @Test
    fun theCodeIsInTheLogAndNotOnTheScreen() {
        (0..20).map { "-$it" }.forEach { code ->
            assertFalse(refusal(code).userMessage().any { it.isDigit() }, code)
            assertTrue("code $code" in refusal(code).message.orEmpty(), code)
        }
    }
}
