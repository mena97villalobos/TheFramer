package com.mena97villalobos.theframer.tv.protocol

import kotlin.io.encoding.Base64

/** Channel names on the TV's WebSocket API. */
internal object FrameChannel {
    const val REMOTE = "samsung.remote.control"
    const val ART = "com.samsung.art-app"
}

/** The name the TV lists under connected devices and shows in its Allow prompt. */
internal const val CLIENT_NAME = "TheFramer"

/** Standard base64 with padding of the UTF-8 display name, as both reference libraries send it. */
internal fun encodeClientName(name: String = CLIENT_NAME): String = Base64.Default.encode(name.encodeToByteArray())

/** Where the TV listens. Production is always TLS WebSockets on 8002 and plain HTTP on 8001. */
internal data class TvEndpoint(
    val host: String,
    val tls: Boolean = true,
    val wsPort: Int = PRODUCTION_WS_PORT,
    val restPort: Int = PRODUCTION_REST_PORT,
) {
    /** The WebSocket URL of [channel]; the token is only sent when known. */
    fun channelUrl(channel: String, name: String, token: String?): String {
        val scheme = if (tls) "wss" else "ws"
        val query = buildString {
            append("name=").append(percentEncode(name))
            if (!token.isNullOrBlank()) append("&token=").append(percentEncode(token))
        }
        return "$scheme://${hostForUrl()}:$wsPort/api/v2/channels/$channel?$query"
    }

    /** The REST device-info URL. */
    fun deviceInfoUrl(): String = "http://${hostForUrl()}:$restPort/api/v2/"

    private fun hostForUrl(): String = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host

    companion object {
        const val PRODUCTION_WS_PORT = 8002
        const val PRODUCTION_REST_PORT = 8001
    }
}

private const val ASCII_LIMIT = 128
private const val NIBBLE = 4
private const val NIBBLE_MASK = 0xF
private const val HEX = "0123456789ABCDEF"

private fun percentEncode(value: String): String = buildString {
    value.encodeToByteArray().forEach { byte ->
        val c = byte.toInt().toChar()
        val unreserved = (c.isLetterOrDigit() && c.code < ASCII_LIMIT) || c in "-._~"
        if (unreserved) {
            append(c)
        } else {
            append('%')
            append(HEX[(byte.toInt() shr NIBBLE) and NIBBLE_MASK])
            append(HEX[byte.toInt() and NIBBLE_MASK])
        }
    }
}
