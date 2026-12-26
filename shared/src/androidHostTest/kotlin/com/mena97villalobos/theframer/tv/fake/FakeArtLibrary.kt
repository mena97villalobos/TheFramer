package com.mena97villalobos.theframer.tv.fake

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import javax.net.ssl.SSLContext

/**
 * The fake TV's art library: listing, thumbnails, delete, favourites and the slideshow. The replies have the
 * fields of those a 2022 Frame (art API 4.3.4.0) sent, as the samsungframetv project documents them
 * (https://github.com/NickWaterton/samsung-tv-ws-api), and of that project's notes on art API 6.0. The values are made
 * up, and nothing here was seen on a real 2026 Frame.
 *
 * - `get_content_list` lists My Photos (`MY-C0002`), one Art Store picture (`MY-C0008`), and each favourite a second
 *   time under `MY-C0004`.
 * - `get_thumbnail_list` answers with `conn_info` for its own transfer socket and sends each known picture there, in
 *   the D2D framing. Unknown ids are left out and the socket closes early, as the reference project reports.
 * - The slideshow answers to `slideshow` from art API 4 on and to `auto_rotation` before; the other name gets error
 *   -9 on the old API and no answer on the new one.
 * - `get_available_slideshow_intervals` exists only on art API 6.
 */
class FakeArtLibrary internal constructor(
    private val scope: CoroutineScope,
    bindAddress: InetAddress,
    tls: SSLContext?,
    private val advertisedHost: String,
    private val uploaded: (String) -> ByteArray?,
    private val behaviour: () -> FakeFrameTv.Behaviour,
) : AutoCloseable {
    /** Content ids in My Photos, oldest first. */
    val photos: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** The date each upload was sent with, which the TV keeps as it came; other pictures have [DEFAULT_DATE]. */
    val dates: MutableMap<String, String> = Collections.synchronizedMap(mutableMapOf())

    /** Content ids marked as favourites. */
    val favourites: MutableSet<String> = Collections.synchronizedSet(linkedSetOf())

    /** Every `delete_image_list` request's ids, in order. */
    val deleteRequests: MutableList<List<String>> = Collections.synchronizedList(mutableListOf())

    /** Brightness and colour tone, by the TV's names for them. */
    val look: MutableMap<String, Int> =
        Collections.synchronizedMap(mutableMapOf("brightness" to 0, "color_temperature" to 3))

    /** The slideshow as last set: minutes or "off", folder and type. */
    @Volatile
    var slideshow: Slideshow = Slideshow("off", "MY-C0002", "slideshow")

    /** The slideshow setting the fake stores. */
    data class Slideshow(val value: String, val categoryId: String, val type: String)

    private val pendingThumbnails = ConcurrentLinkedQueue<List<String>>()
    private val plainListener = ServerSocket(0, BACKLOG, bindAddress)
    private val securedListener: ServerSocket? = tls?.serverSocketFactory?.createServerSocket(0, BACKLOG, bindAddress)

    init {
        acceptLoop(plainListener)
        securedListener?.let(::acceptLoop)
    }

    /**
     * The thumbnail bytes the fake sends for [contentId]: the uploaded JPEG itself for a picture sent to the fake, so
     * an emulator shows it, or else a JPEG marker and the id, so tests can tell them apart.
     */
    fun thumbnailFor(contentId: String): ByteArray = uploaded(contentId)
        ?: (byteArrayOf(JPEG_FF, JPEG_D8) + contentId.encodeToByteArray() + byteArrayOf(JPEG_FF, JPEG_D9))

    override fun close() {
        plainListener.close()
        securedListener?.close()
    }

    /** Answers [request] when it belongs to the library; returns false for anything else. */
    internal suspend fun handle(request: String, requestId: String, inner: JsonObject, reply: Reply): Boolean {
        when (request) {
            "get_content_list" -> reply.send(contentList(requestId))

            "get_thumbnail_list" -> if (behaviour().answerThumbnails) reply.send(thumbnailList(requestId, inner))

            "delete_image_list" -> delete(requestId, inner)?.let { reply.send(it) }

            "change_favorite" -> reply.send(changeFavourite(requestId, inner))

            else -> return handleLook(request, requestId, inner, reply) ||
                handleSlideshow(request, requestId, inner, reply)
        }
        return true
    }

    /**
     * Brightness and colour tone, from art API 4 on. The reply is the one recorded from a 2022 Frame, down to its
     * numbers in strings; that the setters answer with the new value is an assumption.
     */
    private suspend fun handleLook(request: String, requestId: String, inner: JsonObject, reply: Reply): Boolean {
        val item = LOOK_SETTERS[request]
        val current = behaviour()
        if (item != null && current.hasLookSettings && current.takesLookSettings) {
            look[item] = inner["value"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            reply.send(
                buildJsonObject {
                    put("event", request)
                    put("request_id", requestId)
                    put("value", look.getValue(item).toString())
                },
            )
        }
        val asked = request == "get_artmode_settings"
        if (asked && current.hasLookSettings) reply.send(lookSettings(requestId))
        return asked || item != null
    }

    private fun lookSettings(requestId: String): JsonObject {
        fun number(item: String, min: Int, max: Int) = buildJsonObject {
            put("item", item)
            put("value", look.getValue(item).toString())
            put("min", min.toString())
            put("max", max.toString())
        }
        val timer = buildJsonObject {
            put("item", "motion_timer")
            put("value", "off")
            put("valid_values", """["off", "5", "15"]""")
        }
        return buildJsonObject {
            put("event", "get_artmode_settings")
            put("request_id", requestId)
            put(
                "data",
                buildJsonArray {
                    add(number("brightness", 0, 10))
                    add(number("color_temperature", -5, 5))
                    add(timer)
                }.toString(),
            )
        }
    }

    private suspend fun handleSlideshow(request: String, requestId: String, inner: JsonObject, reply: Reply): Boolean {
        val api = apiMajor()
        val slideshowName = if (api < SLIDESHOW_API) "auto_rotation" else "slideshow"
        val otherName = if (api < SLIDESHOW_API) "slideshow" else "auto_rotation"
        when (request) {
            "get_${slideshowName}_status" -> reply.send(slideshowStatus(requestId))
            "set_${slideshowName}_status" -> reply.send(setSlideshow(requestId, inner))
            "get_${otherName}_status", "set_${otherName}_status" -> if (api < SLIDESHOW_API) reply.error("-9")
            "get_available_slideshow_intervals" -> if (api >= INTERVALS_API) reply.send(intervals(requestId))
            else -> return false
        }
        return true
    }

    /** How the fake sends a reply or an `error` for the request being handled. */
    internal interface Reply {
        /** Sends [inner] as a `d2d_service_message`. */
        suspend fun send(inner: JsonObject)

        /** Sends an `error` event with [code]. */
        suspend fun error(code: String)
    }

    private fun apiMajor(): Int = behaviour().apiVersion.substringBefore('.').toIntOrNull() ?: SLIDESHOW_API

    private fun contentList(requestId: String): JsonObject {
        val items = buildJsonArray {
            synchronized(photos) { photos.toList() }.forEach { add(item(it, "MY-C0002")) }
            add(item(STORE_ART, "MY-C0008"))
            synchronized(favourites) { favourites.toList() }.forEach { add(item(it, "MY-C0004")) }
        }
        return buildJsonObject {
            put("event", "get_content_list")
            put("request_id", requestId)
            put("content_list", behaviour().contentListText ?: encodeList(items))
        }
    }

    private fun item(contentId: String, categoryId: String): JsonObject = buildJsonObject {
        put("content_id", contentId)
        put("category_id", categoryId)
        put("slideshow", "false")
        put("matte_id", "none")
        put("portrait_matte_id", "none")
        put("width", PANEL_WIDTH)
        put("height", PANEL_HEIGHT)
        put("image_date", if (contentId.startsWith("MY")) dates[contentId] ?: DEFAULT_DATE else "")
        put("content_type", if (contentId.startsWith("MY")) "mobile" else "server")
    }

    /** Art API 6.0 is reported to send some nested lists with HTML entities in place of quotes. */
    private fun encodeList(items: JsonArray): String {
        val text = items.toString()
        return if (behaviour().entityEncodedLists) text.replace("\"", "&#34;") else text
    }

    private fun known(contentId: String): Boolean = contentId == STORE_ART || contentId in photos

    private fun thumbnailList(requestId: String, inner: JsonObject): JsonObject {
        val ids = (inner["content_id_list"] as? JsonArray).orEmpty().mapNotNull { element ->
            (element as? JsonObject)?.get("content_id")?.jsonPrimitive?.content
        }
        pendingThumbnails += ids
        val secured = behaviour().securedThumbnails
        val listener = if (secured) checkNotNull(securedListener) { "keytool unavailable" } else plainListener
        val port = listener.localPort
        val connInfo = buildJsonObject {
            put("contentInfo", """{"d2d_mode": "socket", "connection_id": "", "request_id": "", "id": "$requestId"}""")
            put("event", "get_d2d_connection")
            put("ip", advertisedHost)
            put("port", port.toString())
            put("key", UUID.randomUUID().toString().take(KEY_LENGTH))
            put("stat", "ok")
            put("mode", "socket")
            put("secured", secured)
        }
        return buildJsonObject {
            put("event", "get_thumbnail_list")
            put("request_id", requestId)
            put("content_id", ids.firstOrNull().orEmpty())
            put("file_type", "jpg")
            put(
                "content_list",
                buildJsonArray { ids.forEach { add(buildJsonObject { put("content_id", it) }) } }.toString(),
            )
            put("conn_info", connInfo.toString())
            put("content_list_count", ids.size)
        }
    }

    private fun acceptLoop(listener: ServerSocket) {
        scope.launch {
            while (!listener.isClosed) {
                val socket = runCatching { listener.accept() }.getOrNull() ?: break
                launch { socket.use { sendThumbnails(it) } }
            }
        }
    }

    private fun sendThumbnails(socket: Socket) {
        val ids = pendingThumbnails.poll() ?: return
        val output = DataOutputStream(socket.getOutputStream())
        ids.forEachIndexed { index, id ->
            // The TV leaves out what it has no thumbnail for; with nothing after it, the socket just closes.
            if (!known(id)) return@forEachIndexed
            val bytes = thumbnailFor(id)
            val header = buildJsonObject {
                put("num", index)
                put("total", ids.size)
                put("fileLength", bytes.size)
                put("fileType", "jpg")
                put("fileID", id)
            }.toString().encodeToByteArray()
            output.writeInt(header.size)
            output.write(header)
            output.write(bytes)
        }
        output.flush()
    }

    private fun delete(requestId: String, inner: JsonObject): JsonObject? {
        val ids = (inner["content_id_list"] as? JsonArray).orEmpty().mapNotNull { element ->
            (element as? JsonObject)?.get("content_id")?.jsonPrimitive?.content
        }
        deleteRequests += ids
        photos.removeAll(ids.toSet())
        favourites.removeAll(ids.toSet())
        if (!behaviour().answerDelete) return null
        return buildJsonObject {
            put("event", "delete_image_list")
            put("request_id", requestId)
            put(
                "content_id_list",
                buildJsonArray { ids.forEach { add(buildJsonObject { put("content_id", it) }) } }.toString(),
            )
        }
    }

    private fun changeFavourite(requestId: String, inner: JsonObject): JsonObject {
        val id = inner["content_id"]?.jsonPrimitive?.content.orEmpty()
        val on = inner["status"]?.jsonPrimitive?.content == "on"
        if (known(id) && behaviour().applyFavourites) {
            if (on) favourites += id else favourites -= id
        }
        return buildJsonObject {
            put("event", "favorite_changed")
            put("request_id", requestId)
            put("content_id", id)
            put("status", if (on) "on" else "off")
        }
    }

    private fun slideshowStatus(requestId: String): JsonObject {
        val current = slideshow
        return buildJsonObject {
            put("event", "get_slideshow_status")
            put("request_id", requestId)
            put("value", current.value)
            put("category_id", current.categoryId)
            put("sub_category_id", "")
            put("current_content_id", synchronized(photos) { photos.firstOrNull() } ?: STORE_ART)
            put("type", current.type)
            put("content_list", "")
        }
    }

    private fun setSlideshow(requestId: String, inner: JsonObject): JsonObject {
        val value = inner["value"]?.jsonPrimitive?.content ?: "off"
        val category = inner["category_id"]?.jsonPrimitive?.content ?: "MY-C0002"
        val type = inner["type"]?.jsonPrimitive?.content ?: "slideshow"
        slideshow = Slideshow(value, category, type)
        return buildJsonObject {
            put("event", "set_slideshow_status")
            put("request_id", requestId)
            put("value", value)
            put("category_id", category)
            put("type", type)
        }
    }

    private fun intervals(requestId: String): JsonObject = buildJsonObject {
        put("event", "get_available_slideshow_intervals")
        put("request_id", requestId)
        put("slideshow_interval", encodeList(buildJsonArray { INTERVALS.forEach { add(JsonPrimitive(it)) } }))
    }

    companion object {
        /** The Art Store picture every listing includes. */
        const val STORE_ART = "SAM-S0397"

        /** The date of a picture that did not come from an upload. */
        const val DEFAULT_DATE = "2026:12:19 12:00:00"

        /** The intervals the fake art API 6 offers, as the reference project lists them. */
        val INTERVALS = listOf("3", "15", "60", "720", "1440", "10080")

        private val LOOK_SETTERS =
            mapOf("set_brightness" to "brightness", "set_color_temperature" to "color_temperature")

        private const val BACKLOG = 8
        private const val KEY_LENGTH = 8
        private const val SLIDESHOW_API = 4
        private const val INTERVALS_API = 6
        private const val PANEL_WIDTH = 3840
        private const val PANEL_HEIGHT = 2160
        private const val JPEG_FF = 0xFF.toByte()
        private const val JPEG_D8 = 0xD8.toByte()
        private const val JPEG_D9 = 0xD9.toByte()
    }
}

private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()
