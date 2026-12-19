package com.mena97villalobos.theframer.tv.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SsdpParsingTest {
    @Test
    fun locationHostIsTheTvAddress() {
        val response = listOf(
            "HTTP/1.1 200 OK",
            "CACHE-CONTROL: max-age=1800",
            "Location: http://192.168.1.42:7676/smp_15_",
            "SERVER: SHP, UPnP/1.0, Samsung UPnP SDK/1.0",
            "ST: urn:samsung.com:device:RemoteControlReceiver:1",
            "USN: uuid:0ee6b6a0::urn:samsung.com:device:RemoteControlReceiver:1",
            "",
            "",
        ).joinToString("\r\n")
        assertEquals("192.168.1.42", parseSsdpLocationHost(response))
    }

    @Test
    fun headerNamesAreCaseInsensitiveAndPortIsOptional() {
        assertEquals("10.0.0.7", parseSsdpLocationHost("HTTP/1.1 200 OK\nlocation:http://10.0.0.7/desc.xml\n"))
        assertEquals("fe80::1", parseSsdpLocationHost("HTTP/1.1 200 OK\r\nLOCATION: http://[fe80::1]:7676/x\r\n"))
    }

    @Test
    fun responseWithoutLocationIsIgnored() {
        assertNull(parseSsdpLocationHost("HTTP/1.1 200 OK\r\nST: upnp:rootdevice\r\n"))
        assertNull(parseSsdpLocationHost("LOCATION: not a url"))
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
