package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TvLogTest {
    @Test
    fun suppressedIoErrorIsFollowed() {
        val io = IllegalStateException("unexpected end of stream on http://192.168.1.5:8001/...")
        val error = FrameTvException.Unreachable("the TV at 192.168.1.5").apply { addSuppressed(io) }
        assertEquals(
            "Connecting failed: Unreachable: Could not reach the TV at 192.168.1.5 <- " +
                "IllegalStateException: unexpected end of stream on http://192.168.1.5:8001/...",
            describeTvFailure("Connecting failed", error),
        )
    }

    @Test
    fun pairingTokenIsBlankedOut() {
        val error = IllegalStateException(
            "failed wss://10.0.0.2:8002/api/v2/channels/samsung.remote.control?name=VGhlRnJhbWVy&token=12345678 x",
        )
        val line = describeTvFailure("Pairing failed", error)
        assertFalse("12345678" in line)
        assertTrue("token=REDACTED x" in line)
    }
}
