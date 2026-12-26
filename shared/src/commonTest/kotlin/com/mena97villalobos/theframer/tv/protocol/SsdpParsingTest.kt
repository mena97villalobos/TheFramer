package com.mena97villalobos.theframer.tv.protocol

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SsdpParsingTest {
    @Test
    fun aTvsAnswerIsOne() {
        val response = listOf(
            "HTTP/1.1 200 OK",
            "CACHE-CONTROL: max-age=1800",
            "Location: http://192.168.1.42:7676/smp_15_",
            "ST: urn:samsung.com:device:RemoteControlReceiver:1",
            "",
            "",
        ).joinToString("\r\n")
        assertTrue(isSsdpAnswer(response))
    }

    @Test
    fun otherDevicesAndOtherMessagesAreNot() {
        assertFalse(isSsdpAnswer("HTTP/1.1 200 OK\r\nST: upnp:rootdevice\r\n"))
        assertFalse(isSsdpAnswer(ssdpSearchMessage()))
        assertFalse(isSsdpAnswer(""))
    }

    @Test
    fun searchMessageAsksForRemoteControlReceivers() {
        val message = ssdpSearchMessage()
        assertTrue(message.startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue("ST: urn:samsung.com:device:RemoteControlReceiver:1\r\n" in message)
        assertTrue("MX: 2\r\n" in message)
        assertTrue("""MAN: "ssdp:discover"""" in message.split("\r\n"))
        assertTrue(message.endsWith("\r\n\r\n"))
    }
}
