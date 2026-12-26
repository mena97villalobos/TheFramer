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

    /** The settings of art mode that are a number, by the TV's names for them. */
    val look: MutableMap<String, Int> =
        mapOf("brightness" to 0, "color_temperature" to 3, "motion_sensitivity" to 2)
            .toMutableMap().let { Collections.synchronizedMap(it) }

    /** After how many minutes without movement the screen goes off, or `off`. */
    @Volatile
    var sleep: String = "off"

    /** Whether the brightness follows the room, `on` or `off`. */
    @Volatile
    var roomLight: String = "off"

    /** What art mode shows. */
    @Volatile
    var current: String = STORE_ART

    /** The mat of each picture that has one. */
    val mats: MutableMap<String, String> = Collections.synchronizedMap(mutableMapOf())

    /** The filter last put on each picture. */
    val filters: MutableMap<String, String> = Collections.synchronizedMap(mutableMapOf())

    /** The slideshow as last set: minutes or "off", folder and type. */
    @Volatile
    var slideshow: Slideshow = Slideshow("off", "MY-C0002", "slideshow")

    /** The slideshow setting the fake stores. */
    data class Slideshow(val value: String, val categoryId: String, val type: String)

    /** What the next socket gets: these [ids], each with [bytesOf] it, or without a file where that is null. */
    private class Transfer(val ids: List<String>, val bytesOf: (String) -> ByteArray?)

    private val pendingThumbnails = ConcurrentLinkedQueue<Transfer>()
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
                handleSlideshow(request, requestId, inner, reply) ||
                handleMats(request, requestId, inner, reply) ||
                handleFilters(request, requestId, inner, reply)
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
        val value = inner["value"]?.jsonPrimitive?.content.orEmpty()
        // These two answer nothing, as some setters are reported to.
        val isSwitch = request == "set_motion_timer" || request == "set_brightness_sensor_setting"
        if (isSwitch && current.takesLookSettings) {
            if (request == "set_motion_timer") sleep = value else roomLight = value
        }
        return asked || isSwitch || item != null
    }

    /**
     * The picture on the screen, mats and free space. The mats are those a 2022 Frame listed; the free space exists
     * only on art API 6.
     */
    private suspend fun handleMats(request: String, requestId: String, inner: JsonObject, reply: Reply): Boolean {
        val id = inner["content_id"]?.jsonPrimitive?.content.orEmpty()
        val current = behaviour()
        fun answer(vararg fields: Pair<String, String>) = answerTo(request, requestId, fields.toMap())
        when (request) {
            "get_current_artwork" -> reply.send(answer("content_id" to this.current, "matte_id" to matOf(this.current)))

            "get_matte_list" -> if (current.hasMats) {
                reply.send(answer("matte_type_list" to MAT_TYPES, "matte_color_list" to MAT_COLOURS))
            }

            "change_matte" -> if (current.hasMats) {
                val mat = inner["matte_id"]?.jsonPrimitive?.content.orEmpty()
                if (current.refuseMats) reply.error("-7") else mats[id] = mat
            }

            "get_myphoto_available_memory" ->
                if (apiMajor() >= INTERVALS_API) reply.send(answer("available_memory_byte" to FREE_BYTES.toString()))

            else -> return false
        }
        return true
    }

    private fun answerTo(request: String, requestId: String, fields: Map<String, String>) = buildJsonObject {
        put("event", request)
        put("request_id", requestId)
        fields.forEach { (name, value) -> put(name, value) }
    }

    /** The photo filters, which are those a 2022 Frame listed, and small pictures of what they do. */
    private suspend fun handleFilters(request: String, requestId: String, inner: JsonObject, reply: Reply): Boolean {
        val id = inner["content_id"]?.jsonPrimitive?.content.orEmpty()
        val current = behaviour()
        fun answer(vararg fields: Pair<String, String>) = answerTo(request, requestId, fields.toMap())
        when (request) {
            "get_photo_filter_list" -> if (current.hasMats) reply.send(answer("filter_list" to FILTERS))

            "get_photo_filter_thumbnail_list" -> {
                val names = (inner["filter_id_list"] as? JsonArray).orEmpty().mapNotNull { element ->
                    (element as? JsonObject)?.get("filter_id")?.jsonPrimitive?.content
                }
                pendingThumbnails += Transfer(names) { filterPreview(it) }
                reply.send(answer("conn_info" to connInfo(requestId).toString()))
            }

            "set_photo_filter" -> {
                filters[id] = inner["filter_id"]?.jsonPrimitive?.content.orEmpty()
                if (current.answerFilter) reply.send(answer("content_id" to id))
            }

            else -> return false
        }
        return true
    }

    /** The picture of what [filter] does; the first photo that was sent stands in, or the name in a JPEG's marks. */
    private fun filterPreview(filter: String): ByteArray =
        synchronized(photos) { photos.toList() }.firstNotNullOfOrNull(uploaded)
            ?: (byteArrayOf(JPEG_FF, JPEG_D8) + filter.encodeToByteArray() + byteArrayOf(JPEG_FF, JPEG_D9))

    private fun matOf(contentId: String): String = mats[contentId] ?: "none"

    private fun lookSettings(requestId: String): JsonObject {
        fun number(item: String, min: Int, max: Int) = buildJsonObject {
            put("item", item)
            put("value", look.getValue(item).toString())
            put("min", min.toString())
            put("max", max.toString())
        }
        val timer = buildJsonObject {
            put("item", "motion_timer")
            put("value", sleep)
            put("valid_values", """["off","5","15","30","60","120","240"]""")
        }
        val sensor = buildJsonObject {
            put("item", "brightness_sensor_setting")
            put("value", roomLight)
        }
        return buildJsonObject {
            put("event", "get_artmode_settings")
            put("request_id", requestId)
            put(
                "data",
                buildJsonArray {
                    add(number("brightness", 0, 10))
                    add(number("color_temperature", -5, 5))
                    add(number("motion_sensitivity", 1, 3))
                    add(timer)
                    add(sensor)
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
        put("matte_id", matOf(contentId))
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
        pendingThumbnails += Transfer(ids) { id -> thumbnailFor(id).takeIf { known(id) } }
        return buildJsonObject {
            put("event", "get_thumbnail_list")
            put("request_id", requestId)
            put("content_id", ids.firstOrNull().orEmpty())
            put("file_type", "jpg")
            put(
                "content_list",
                buildJsonArray { ids.forEach { add(buildJsonObject { put("content_id", it) }) } }.toString(),
            )
            put("conn_info", connInfo(requestId).toString())
            put("content_list_count", ids.size)
        }
    }

    /** Where the fake waits with the pictures it was asked for. */
    private fun connInfo(requestId: String): JsonObject {
        val secured = behaviour().securedThumbnails
        val listener = if (secured) checkNotNull(securedListener) { "keytool unavailable" } else plainListener
        val port = listener.localPort
        return buildJsonObject {
            put("contentInfo", """{"d2d_mode": "socket", "connection_id": "", "request_id": "", "id": "$requestId"}""")
            put("event", "get_d2d_connection")
            put("ip", advertisedHost)
            put("port", port.toString())
            put("key", UUID.randomUUID().toString().take(KEY_LENGTH))
            put("stat", "ok")
            put("mode", "socket")
            put("secured", secured)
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
        val transfer = pendingThumbnails.poll() ?: return
        val ids = transfer.ids
        val output = DataOutputStream(socket.getOutputStream())
        ids.forEachIndexed { index, id ->
            // The TV leaves out what it has no thumbnail for; with nothing after it, the socket just closes.
            val bytes = transfer.bytesOf(id) ?: return@forEachIndexed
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
            mapOf(
                "set_brightness" to "brightness",
                "set_color_temperature" to "color_temperature",
                "set_motion_sensitivity" to "motion_sensitivity",
            )

        /** The free space the fake has. */
        const val FREE_BYTES = 3_250_000_000L

        private val MAT_TYPES = listOf(
            "none", "modernthin", "modern", "modernwide", "flexible", "shadowbox", "panoramic", "triptych", "mix",
            "squares",
        ).joinToString(prefix = "[", postfix = "]") { """{"matte_type": "$it"}""" }

        /** Polar is a little off what a 2022 Frame says, so that it shows whose colours the app has. */
        private val MAT_COLOURS = listOf(
            listOf("black", 34, 34, 33), listOf("neutral", 137, 136, 134), listOf("antique", 224, 219, 210),
            listOf("warm", 231, 231, 223), listOf("polar", 240, 238, 236), listOf("sand", 164, 145, 113),
            listOf("seafoam", 90, 104, 101), listOf("sage", 170, 176, 141), listOf("burgandy", 98, 39, 46),
            listOf("navy", 39, 53, 74), listOf("apricot", 239, 188, 96), listOf("byzantine", 136, 86, 137),
            listOf("lavender", 182, 171, 177), listOf("redorange", 219, 103, 66), listOf("skyblue", 105, 192, 211),
            listOf("turquoise", 46, 150, 141),
        ).joinToString(prefix = "[", postfix = "]") { (name, red, green, blue) ->
            """{"color": "$name", "R": $red, "G": $green, "B": $blue}"""
        }

        private val FILTERS = listOf("None", "Aqua", "ArtDeco", "Ink", "Wash", "Pastel", "Feuve")
            .joinToString(prefix = "[", postfix = "]") { """{"filter_id": "$it"}""" }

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
