package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val UNKNOWN_DATE = "0000:00:00 00:00:00"
private const val HEADER_LENGTH_BYTES = 4
private const val BITS_PER_BYTE = 8

/** One art-app request: the inner object and the WebSocket frame carrying it as a JSON string. */
internal data class ArtRequest(val id: String, val inner: JsonObject) {
    /** The `request` name, for error messages. */
    val name: String get() = inner.string("request").orEmpty()

    /** The `ms.channel.emit` frame to send. */
    fun toFrame(): String = buildJsonObject {
        put("method", "ms.channel.emit")
        put(
            "params",
            buildJsonObject {
                put("event", "art_app_request")
                put("to", "host")
                put("data", inner.toString())
            },
        )
    }.toString()
}

/** Builds a request; `id` and `request_id` are the same fresh uuid so old and new APIs can both answer. */
internal fun artRequest(request: String, id: String, fields: Map<String, JsonElement> = emptyMap()): ArtRequest =
    ArtRequest(
        id = id,
        inner = buildJsonObject {
            put("request", request)
            put("id", id)
            put("request_id", id)
            fields.forEach { (key, value) -> put(key, value) }
        },
    )

/** `send_image` for a JPEG, with no matte and a socket D2D connection. */
internal fun sendImageRequest(id: String, fileSize: Long, imageDate: String, connectionId: Long): ArtRequest =
    artRequest(
        request = "send_image",
        id = id,
        fields = mapOf(
            "file_type" to JsonPrimitive("jpg"),
            "file_size" to JsonPrimitive(fileSize),
            "image_date" to JsonPrimitive(imageDate.ifBlank { UNKNOWN_DATE }),
            "matte_id" to JsonPrimitive("none"),
            "portrait_matte_id" to JsonPrimitive("none"),
            "conn_info" to buildJsonObject {
                put("d2d_mode", "socket")
                put("connection_id", connectionId)
                put("id", id)
            },
        ),
    )

/** `select_image` with `show: true` and an explicit null category. */
internal fun selectImageRequest(id: String, contentId: String): ArtRequest = artRequest(
    request = "select_image",
    id = id,
    fields = mapOf(
        "content_id" to JsonPrimitive(contentId),
        "category_id" to JsonNull,
        "show" to JsonPrimitive(true),
    ),
)

/** Where to open the D2D upload socket, from a `ready_to_use` reply. */
internal data class D2dConnection(val ip: String, val port: Int, val key: String, val secured: Boolean)

private const val LAST_PORT = 65_535

/**
 * Reads `conn_info` (a JSON string, or an object on some versions) out of a `ready_to_use` reply. The transfer goes to
 * [host], the TV this app is connected to, whatever address the reply names: a reply must not be able to send a
 * picture to another device or to the internet.
 */
internal fun parseConnInfo(reply: ArtReply, host: String): D2dConnection? {
    val info = reply.body["conn_info"].decodeNestedObject()
    val port = info?.string("port")?.trim()?.toIntOrNull()?.takeIf { it in 1..LAST_PORT }
    val key = info?.string("key")
    return if (port == null || key == null) {
        null
    } else {
        val secured = info.string("secured")?.toBooleanStrictOrNull() == true
        D2dConnection(ip = host, port = port, key = key, secured = secured)
    }
}

/** The D2D header: a 4-byte big-endian length, then this JSON in ASCII; the file bytes follow. */
internal fun d2dHeader(fileLength: Long, secKey: String): ByteArray {
    val json = buildJsonObject {
        put("num", 0)
        put("total", 1)
        put("fileLength", fileLength)
        put("fileName", "image")
        put("fileType", "jpg")
        put("secKey", secKey)
        put("version", "0.0.1")
    }.toString().encodeToByteArray()
    val length = json.size
    val prefix = ByteArray(HEADER_LENGTH_BYTES) { index ->
        (length shr (BITS_PER_BYTE * (HEADER_LENGTH_BYTES - 1 - index))).toByte()
    }
    return prefix + json
}
