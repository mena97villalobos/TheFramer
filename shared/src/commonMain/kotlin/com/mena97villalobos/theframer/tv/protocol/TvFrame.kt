package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** A WebSocket text frame from the TV, decoded. */
internal sealed interface TvFrame {
    /**
     * `ms.channel.connect`: our [token], if the TV sent one at the top level or with our client entry. Without one,
     * [strayToken] is what it listed for a client that may be this app or another device.
     */
    data class Connected(val token: String?, val strayToken: String? = null) : TvFrame

    /** `ms.channel.ready`, sent on the art channel after connect. */
    data object Ready : TvFrame

    /** `ms.channel.timeOut`: no or bad token, or Allow was not pressed in time. */
    data object ChannelTimeOut : TvFrame

    /** `ms.channel.unauthorized`: most likely the user pressed Deny. */
    data object Unauthorized : TvFrame

    /** `d2d_service_message`: an art-app reply or pushed event, with `data` decoded a second time. */
    data class ArtMessage(val message: ArtReply) : TvFrame

    /** Any other event (clientConnect, clientDisconnect and the like), ignored by the client. */
    data class Other(val event: String?) : TvFrame
}

/** The inner object of an art reply. */
internal data class ArtReply(val body: JsonObject) {
    /** The sub-event; differs between API versions, so never use it for correlation alone. */
    val event: String? get() = body.string("event")

    /** `request_id` when present, otherwise `id` (old APIs). Pushed events may have neither. */
    val correlationId: String? get() = body.string("request_id") ?: body.string("id")

    /** `error_code`, a string on the wire, when [event] is `error`. */
    val errorCode: String? get() = if (event == "error") body.string("error_code") ?: "" else null

    /** A field as a string, whether the TV sent it as a string, number or bool. */
    fun string(key: String): String? = body.string(key)
}

private val lenientJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/** A field as text whatever its JSON type; null when missing or JSON null. */
internal fun JsonObject.string(key: String): String? = when (val value = this[key]) {
    null, is JsonNull -> null
    is JsonPrimitive -> value.contentOrNull
    else -> value.toString()
}

/** Parses a JSON value that may be an object or a string holding an object (the TV double-encodes). */
internal fun JsonElement?.decodeNestedObject(): JsonObject? = when (this) {
    is JsonObject -> this
    is JsonPrimitive -> if (isString) parseObjectOrNull(content) else null
    else -> null
}

/** Parses [text] as a JSON object, or null. */
internal fun parseObjectOrNull(text: String): JsonObject? =
    runCatching { lenientJson.parseToJsonElement(text) as? JsonObject }.getOrNull()

/** Decodes one text frame. Returns null when it is not JSON at all. */
internal fun parseTvFrame(text: String, ownName: String = encodeClientName()): TvFrame? =
    parseObjectOrNull(text.trim())?.let { root -> classifyFrame(root, ownName) }

private fun classifyFrame(root: JsonObject, ownName: String): TvFrame = when (val event = root.string("event")) {
    "ms.channel.connect" -> readTokens(root["data"] as? JsonObject, ownName)

    "ms.channel.ready" -> TvFrame.Ready

    "ms.channel.timeOut" -> TvFrame.ChannelTimeOut

    "ms.channel.unauthorized" -> TvFrame.Unauthorized

    "d2d_service_message" ->
        root["data"].decodeNestedObject()?.let { TvFrame.ArtMessage(ArtReply(it)) } ?: TvFrame.Other(event)

    else -> TvFrame.Other(event)
}

private data class ClientToken(val id: String?, val name: String?, val isHost: Boolean, val token: String)

/**
 * The token from `ms.channel.connect` data: top-level `token` (int or string) first, then
 * `clients[].attributes.token` of the entry with our name, or with the id the TV gave this connection.
 */
private fun readTokens(data: JsonObject?, ownName: String): TvFrame.Connected {
    val topLevel = data?.string("token")?.takeIf { it.isNotBlank() }
    val ownId = data?.string("id")
    val listed = clientTokens((data?.get("clients") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject })
    val own = listed.firstOrNull { it.name == ownName } ?: listed.firstOrNull { ownId != null && it.id == ownId }
    val token = topLevel ?: own?.token
    return TvFrame.Connected(token, strayToken = listed.firstOrNull { token == null && !it.isHost }?.token)
}

private fun clientTokens(clients: List<JsonObject>): List<ClientToken> = clients.mapNotNull { client ->
    val attributes = client["attributes"].decodeNestedObject()
    attributes?.string("token")?.takeIf { it.isNotBlank() }?.let { token ->
        ClientToken(
            id = client.string("id"),
            name = attributes.string("name") ?: client.string("deviceName"),
            isHost = (client["isHost"] as? JsonPrimitive)?.booleanOrNull == true,
            token = token,
        )
    }
}
