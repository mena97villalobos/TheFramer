package com.mena97villalobos.theframer.tv.protocol

/** SSDP multicast address and port. */
internal const val SSDP_ADDRESS = "239.255.255.250"
internal const val SSDP_PORT = 1900

private const val REMOTE_CONTROL_RECEIVER = "urn:samsung.com:device:RemoteControlReceiver:1"

/** The M-SEARCH datagram for Samsung TV remote-control receivers. */
internal fun ssdpSearchMessage(): String = listOf(
    "M-SEARCH * HTTP/1.1",
    "HOST: $SSDP_ADDRESS:$SSDP_PORT",
    "MAN: \"ssdp:discover\"",
    "MX: 2",
    "ST: $REMOTE_CONTROL_RECEIVER",
    "",
    "",
).joinToString("\r\n")

/**
 * Whether [response] is a device's answer to [ssdpSearchMessage]. The address in its LOCATION is not read: the sender
 * of the packet is the TV, while LOCATION may name any host, on this network or on the internet.
 */
internal fun isSsdpAnswer(response: String): Boolean =
    response.startsWith("HTTP/1.1 200", ignoreCase = true) && REMOTE_CONTROL_RECEIVER in response
