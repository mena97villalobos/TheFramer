package com.mena97villalobos.theframer.tv.protocol

/** SSDP multicast address and port. */
internal const val SSDP_ADDRESS = "239.255.255.250"
internal const val SSDP_PORT = 1900

/** The M-SEARCH datagram for Samsung TV remote-control receivers. */
internal fun ssdpSearchMessage(): String = listOf(
    "M-SEARCH * HTTP/1.1",
    "HOST: $SSDP_ADDRESS:$SSDP_PORT",
    "MAN: \"ssdp:discover\"",
    "MX: 2",
    "ST: urn:samsung.com:device:RemoteControlReceiver:1",
    "",
    "",
).joinToString("\r\n")

/** An SSDP response's LOCATION host (the TV's IP), or null when there is none. */
internal fun parseSsdpLocationHost(response: String): String? {
    val location = response.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.substringBefore(':').trim().equals("location", ignoreCase = true) }
        ?.substringAfter(':')
        ?.trim()
    return location?.let(::hostOfUrl)
}

private fun hostOfUrl(url: String): String? {
    val authority = url.substringAfter("://", missingDelimiterValue = "")
        .substringBefore('/')
        .substringBefore('?')
        .substringAfterLast('@')
    val host = if (authority.startsWith("[")) {
        authority.substringAfter('[').substringBefore(']')
    } else {
        authority.substringBefore(':')
    }
    return host.takeIf { it.isNotBlank() }
}
