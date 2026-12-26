package com.mena97villalobos.theframer.tv.fake

import io.ktor.http.ContentType
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * A fake Samsung The Frame, written from the message sequences open-source clients document (samsungtvws and
 * samsungframetv, see the README), not from the app's client code. It shares no builder or parser with the client:
 * every frame is assembled here by hand.
 *
 * - WebSocket channels `samsung.remote.control` (pairing) and `com.samsung.art-app` on [wsPort], plain ws.
 * - REST device info `GET /api/v2/` on [httpPort], plain http.
 * - The D2D upload listener on [uploadPort] (0 = any), plain TCP or TLS with a self-signed certificate, which checks
 *   the 4-byte big-endian header length, the header's `secKey` and `fileLength`, and the exact byte count.
 */
class FakeFrameTv(
    private val bindHost: String = "127.0.0.1",
    private val wsPortRequested: Int = 0,
    private val httpPortRequested: Int = 0,
    private val uploadPortRequested: Int = 0,
    private val advertisedHost: String = "127.0.0.1",
    @Volatile var behaviour: Behaviour = Behaviour(),
) : AutoCloseable {

    /** How the fake answers; tests change it between steps. */
    data class Behaviour(
        val pairing: Pairing = Pairing.Allow,
        val pairingDelayMillis: Long = 0,
        val tokenAsInt: Boolean = false,
        val securedUpload: Boolean = false,
        val answerSelect: Boolean = false,
        val sendImageReply: Boolean = true,
        val apiVersion: String = "5.0.0.0",
        val artMode: String = "on",
        val securedThumbnails: Boolean = false,
        val entityEncodedLists: Boolean = false,
        val answerDelete: Boolean = true,
        val imageAddedDelayMillis: Long = 0,
        val applyFavourites: Boolean = true,
        /** Whether the remote channel says anything at all once it is open: a TV that is still starting does not. */
        val remoteAnswers: Boolean = true,
        /** What a client with a token the TV forgot gets on the remote channel; null for the same as a new client. */
        val staleToken: Pairing? = null,
        /** Whether the TV says at all that it kept an upload. */
        val confirmUploads: Boolean = true,
        /** The error the TV sends after an upload's header, closing the transfer socket on the rest. */
        val refuseTransfer: String? = null,
        /** The transfer socket takes the header and then stops reading, like a TV that fell asleep. */
        val stallTransfer: Boolean = false,
        /** Falls silent for good right after confirming an upload, on the channel it came from. */
        val silentAfterUpload: Boolean = false,
        /** The art channel opens but its service is not up: no ready, no answers. */
        val artServiceUp: Boolean = true,
        /** Sent in place of the picture list. */
        val contentListText: String? = null,
        val answerThumbnails: Boolean = true,
        /** The pictures the TV refuses to show, and the error it gives for it: -4 is "no such picture". */
        val refuseSelectOf: Set<String> = emptySet(),
        val refuseSelectWith: String = "-4",
        /** Refuses to show an upload before its `image_added` went out: the TV does not know the id until then. */
        val refuseEarlySelect: Boolean = false,
        /** Whether the TV has brightness and colour tone for art, and whether it does what it is told with them. */
        val hasLookSettings: Boolean = true,
        val takesLookSettings: Boolean = true,
        /** Whether art mode goes on and off when told. */
        val takesArtMode: Boolean = true,
        /** Whether the TV has mats and filters, refuses every mat, and says anything after a filter. */
        val hasMats: Boolean = true,
        val refuseMats: Boolean = false,
        val answerFilter: Boolean = true,
        val powerState: String = "on",
        val deviceInfoDelayMillis: Long = 0,
        /** On a reconnect, list another device's token and not this app's. */
        val strangerToken: String? = null,
        val name: String = "Fake Frame",
    )

    /** What the TV does when a client without a valid token opens the remote channel. */
    enum class Pairing { Allow, TimeOut, Unauthorized }

    /** One finished upload. */
    data class Upload(val contentId: String, val bytes: ByteArray, val fileType: String)

    private class PendingUpload(
        val requestId: String,
        val key: String,
        val fileSize: Long,
        val requestData: String,
        val imageDate: String,
        val session: DefaultWebSocketServerSession,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hostClientId = UUID.randomUUID().toString()
    private val issuedTokens: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val pendingUploads = ConcurrentHashMap<String, PendingUpload>()
    private val artSessions: MutableSet<DefaultWebSocketServerSession> = ConcurrentHashMap.newKeySet()
    private val mutedSessions: MutableSet<DefaultWebSocketServerSession> = ConcurrentHashMap.newKeySet()
    private val announced: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var nextContent = 49

    /** The TV's id, as its device info gives it. */
    val deviceId: String = "uuid:$hostClientId"

    /** How many art channels were opened, and how many are open now. */
    val artConnections = AtomicInteger()
    val openArtChannels: Int get() = artSessions.size

    /** How many times the device info was asked for, and the tokens the remote channel was opened with. */
    val deviceInfoRequests = AtomicInteger()
    val remoteTokens: MutableList<String?> = Collections.synchronizedList(mutableListOf())

    /** Every inner art request received, in order, as decoded JSON. */
    val artRequests: MutableList<JsonObject> = Collections.synchronizedList(mutableListOf())

    /** Every upload the D2D listener accepted. */
    val uploads: MutableList<Upload> = Collections.synchronizedList(mutableListOf())

    /** Content ids passed to `select_image`. */
    val selected: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** Names (base64) the remote channel saw, to check the client's display name. */
    val pairingNames: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private lateinit var server: EmbeddedServer<*, *>

    /** My Photos, Favourites, thumbnails and the slideshow. Uploads land in [FakeArtLibrary.photos]. */
    lateinit var library: FakeArtLibrary
        private set

    @Volatile
    private var closed = false
    private lateinit var plainListener: ServerSocket
    private var securedListener: ServerSocket? = null

    var wsPort: Int = 0
        private set
    var httpPort: Int = 0
        private set

    /** The plain D2D port, or the TLS one when [Behaviour.securedUpload] is on. */
    val uploadPort: Int get() = currentListener().localPort

    /** Starts everything and resolves the real ports. */
    fun start(): FakeFrameTv {
        val bindAddress = InetAddress.getByName(bindHost)
        plainListener = ServerSocket(uploadPortRequested, BACKLOG, bindAddress)
        securedListener = selfSignedTlsContext()?.serverSocketFactory?.createServerSocket(0, BACKLOG, bindAddress)
        acceptLoop(plainListener)
        securedListener?.let(::acceptLoop)
        library = FakeArtLibrary(
            scope = scope,
            bindAddress = bindAddress,
            tls = selfSignedTlsContext(),
            advertisedHost = advertisedHost,
            uploaded = { id -> uploads.firstOrNull { it.contentId == id }?.bytes },
            behaviour = { behaviour },
        )
        server = embeddedServer(CIO, configure = {
            connector {
                host = bindHost
                port = wsPortRequested
            }
            connector {
                host = bindHost
                port = httpPortRequested
            }
        }) {
            install(WebSockets)
            routing {
                get("/api/v2/") {
                    deviceInfoRequests.incrementAndGet()
                    delay(behaviour.deviceInfoDelayMillis)
                    call.respondText(deviceInfoJson(), ContentType.Application.Json)
                }
                webSocket("/api/v2/channels/{channel}") {
                    val channel = call.parameters["channel"]
                    val name = call.request.queryParameters["name"]
                    val token = call.request.queryParameters["token"]
                    when (channel) {
                        "samsung.remote.control" -> remoteChannel(name, token)
                        "com.samsung.art-app" -> artChannel(token)
                        else -> close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "unknown channel"))
                    }
                }
            }
        }.start(wait = false)
        val ports = runBlocking { server.engine.resolvedConnectors() }.map { it.port }
        wsPort = ports[0]
        httpPort = ports[1]
        return this
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        library.close()
        plainListener.close()
        securedListener?.close()
        server.stop(0, STOP_MILLIS, TimeUnit.MILLISECONDS)
    }

    /** Pretends the user paired earlier, so a later connection with [token] is accepted. */
    fun acceptToken(token: String) {
        issuedTokens += token
    }

    /** Closes every art channel, as a TV does when it goes to standby. */
    suspend fun dropArtChannels() = artSessions.toList().forEach { it.close() }

    /** Falls silent on the art channels open now without closing them: a TV that lost its Wi-Fi. New ones work. */
    fun goSilent() {
        mutedSessions += artSessions
    }

    /** Announces a picture that another phone sent. */
    suspend fun announce(contentId: String) = artSessions.toList().forEach { session ->
        session.sendD2d(
            buildJsonObject {
                put("event", "image_added")
                put("content_id", contentId)
                put("category_id", "MY-C0002")
            },
        )
    }

    /** Forgets every pairing, as TVs do after a long power cut. */
    fun forgetPairings() = issuedTokens.clear()

    private fun currentListener(): ServerSocket =
        if (behaviour.securedUpload) checkNotNull(securedListener) { "keytool unavailable" } else plainListener

    // ---- remote channel (pairing) ----

    private suspend fun DefaultWebSocketServerSession.remoteChannel(name: String?, token: String?) {
        pairingNames += name.orEmpty()
        remoteTokens += token
        if (!behaviour.remoteAnswers) {
            holdOpen()
            return
        }
        if (token != null && token in issuedTokens) {
            val listedName = if (behaviour.strangerToken == null) name else "U21hcnRUaGluZ3M="
            val listedToken = behaviour.strangerToken ?: token
            // Reconnect with a known token: the 2025 shape, token only under clients[].attributes.
            send(
                """{"event":"ms.channel.connect","from":"host","data":{"clients":[""" +
                    """{"attributes":{"name":null},"deviceName":"Smart Device","id":"$hostClientId","isHost":true},""" +
                    """{"attributes":{"name":"$listedName","token":"$listedToken"},"deviceName":"$listedName",""" +
                    """"id":"${UUID.randomUUID()}","isHost":false}],"id":"${UUID.randomUUID()}"}}""",
            )
            holdOpen()
            return
        }
        val current = behaviour
        delay(current.pairingDelayMillis)
        when (current.staleToken.takeIf { token != null } ?: current.pairing) {
            Pairing.Allow -> {
                val newToken = (TOKEN_BASE + issuedTokens.size).toString()
                issuedTokens += newToken
                val tokenJson = if (current.tokenAsInt) newToken else "\"$newToken\""
                send(
                    """{"data":{"clients":[],"id":"${UUID.randomUUID()}","token":$tokenJson},""" +
                        """"event":"ms.channel.connect","from":"host"}""",
                )
                holdOpen()
            }

            Pairing.TimeOut -> {
                send(TIME_OUT_FRAME)
                close()
            }

            Pairing.Unauthorized -> {
                send("""{"event":"ms.channel.unauthorized","from":"host"}""")
                close()
            }
        }
    }

    private suspend fun DefaultWebSocketServerSession.holdOpen() {
        for (frame in incoming) {
            // The remote channel ignores key presses in this fake.
            frame.frameType
        }
    }

    // ---- art channel ----

    private suspend fun DefaultWebSocketServerSession.artChannel(token: String?) {
        if (token == null || token !in issuedTokens) {
            send(TIME_OUT_FRAME)
            close()
            return
        }
        send(
            """{"data":{"clients":[{"attributes":{},"id":"$hostClientId","isHost":true}],""" +
                """"id":"${UUID.randomUUID()}"},"event":"ms.channel.connect","from":"host"}""",
        )
        send("""{"data":{"id":"${UUID.randomUUID()}"},"event":"ms.channel.clientConnect"}""")
        artSessions += this
        artConnections.incrementAndGet()
        try {
            if (behaviour.artServiceUp) send("""{"data":{},"event":"ms.channel.ready"}""") else mutedSessions += this
            for (frame in incoming) {
                val dataText = (frame as? Frame.Text)?.let { artRequestData(it.readText()) }
                if (dataText != null && this !in mutedSessions) {
                    val inner = json.parseToJsonElement(dataText).jsonObject
                    artRequests += inner
                    handleArtRequest(inner, dataText)
                }
            }
        } finally {
            artSessions -= this
        }
    }

    /** The `params.data` string of an `ms.channel.emit` / `art_app_request` frame, or null for anything else. */
    private fun artRequestData(text: String): String? {
        val outer = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val params = outer?.get("params") as? JsonObject
        val isArtRequest = outer?.get("method")?.jsonPrimitive?.content == "ms.channel.emit" &&
            params?.get("event")?.jsonPrimitive?.content == "art_app_request"
        return if (isArtRequest) params["data"]?.jsonPrimitive?.takeIf { it.isString }?.content else null
    }

    private suspend fun DefaultWebSocketServerSession.handleArtRequest(inner: JsonObject, dataText: String) {
        val requestId = inner["request_id"]?.jsonPrimitive?.content ?: inner["id"]?.jsonPrimitive?.content ?: return
        when (inner["request"]?.jsonPrimitive?.content) {
            "api_version" -> sendD2d(
                buildJsonObject {
                    put("event", "api_version")
                    put("request_id", requestId)
                    put("version", behaviour.apiVersion)
                },
            )

            "get_artmode_status" -> sendD2d(
                buildJsonObject {
                    put("event", "get_artmode_status")
                    put("request_id", requestId)
                    put("value", behaviour.artMode)
                },
            )

            "set_artmode_status" -> {
                if (behaviour.takesArtMode) {
                    behaviour = behaviour.copy(artMode = inner["value"]?.jsonPrimitive?.content.orEmpty())
                }
                // What a real one is reported to send: a push, without the id of the request.
                sendD2d(
                    buildJsonObject {
                        put("event", "art_mode_changed")
                        put("status", behaviour.artMode)
                    },
                )
            }

            "send_image" -> startUpload(inner, requestId, dataText)

            "select_image" -> {
                val contentId = inner["content_id"]?.jsonPrimitive?.content.orEmpty()
                selected += contentId
                library.current = contentId
                val early = behaviour.refuseEarlySelect && contentId !in announced
                if (early || contentId in behaviour.refuseSelectOf) {
                    sendError(requestId, behaviour.refuseSelectWith, dataText)
                } else if (behaviour.answerSelect) {
                    sendD2d(
                        buildJsonObject {
                            put("event", "select_image")
                            put("request_id", requestId)
                        },
                    )
                }
            }

            // 4.x and later stay silent for get_api_version and for requests they do not know.
            else -> handleLibraryRequest(inner, requestId, dataText)
        }
    }

    private suspend fun DefaultWebSocketServerSession.handleLibraryRequest(
        inner: JsonObject,
        requestId: String,
        dataText: String,
    ) {
        val request = inner["request"]?.jsonPrimitive?.content ?: return
        val session = this
        library.handle(
            request,
            requestId,
            inner,
            object : FakeArtLibrary.Reply {
                override suspend fun send(inner: JsonObject) = session.sendD2d(inner)

                override suspend fun error(code: String) = session.sendError(requestId, code, dataText)
            },
        )
    }

    private suspend fun DefaultWebSocketServerSession.startUpload(inner: JsonObject, requestId: String, data: String) {
        val fileType = inner["file_type"]?.jsonPrimitive?.content
        val fileSize = inner["file_size"]?.jsonPrimitive?.content?.toLongOrNull()
        val connInfo = inner["conn_info"] as? JsonObject
        if (fileType != "jpg" || fileSize == null || connInfo?.get("d2d_mode")?.jsonPrimitive?.content != "socket") {
            sendError(requestId, "-6", data)
            return
        }
        val key = UUID.randomUUID().toString().replace("-", "").take(KEY_LENGTH)
        val imageDate = inner["image_date"]?.jsonPrimitive?.content.orEmpty()
        pendingUploads[key] = PendingUpload(requestId, key, fileSize, data, imageDate, this)
        val secured = behaviour.securedUpload
        val contentInfo = buildJsonObject {
            put("d2d_mode", "socket")
            put("connection_id", "")
            put("request_id", "")
            put("id", requestId)
            put("ConnectData", kotlinx.serialization.json.JsonNull)
        }.toString()
        val connInfoText = buildJsonObject {
            put("contentInfo", contentInfo)
            put("event", "get_d2d_connection")
            put("ip", advertisedHost)
            put("port", uploadPort.toString())
            put("key", key)
            put("stat", "ok")
            put("mode", "socket")
            put("secured", secured)
        }.toString()
        sendD2d(
            buildJsonObject {
                put("request_id", requestId)
                put("event", "ready_to_use")
                put("conn_info", connInfoText)
            },
        )
    }

    private suspend fun DefaultWebSocketServerSession.sendD2d(inner: JsonObject) {
        val outer = buildJsonObject {
            put("event", "d2d_service_message")
            put("from", hostClientId)
            put("data", inner.toString())
        }
        send(Frame.Text(outer.toString()))
    }

    private suspend fun DefaultWebSocketServerSession.sendError(requestId: String, code: String, requestData: String) {
        sendD2d(
            buildJsonObject {
                put("request_id", requestId)
                put("event", "error")
                put("request_data", requestData)
                put("error_code", code)
                put("target_client_id", UUID.randomUUID().toString())
            },
        )
    }

    // ---- D2D upload socket ----

    private fun acceptLoop(listener: ServerSocket) {
        scope.launch {
            while (!listener.isClosed) {
                val socket = runCatching { listener.accept() }.getOrNull() ?: break
                launch { socket.use { receiveUpload(it) } }
            }
        }
    }

    private suspend fun receiveUpload(socket: Socket) {
        socket.soTimeout = READ_TIMEOUT_MILLIS
        val input = DataInputStream(socket.getInputStream())
        val headerBytes = ByteArray(input.readInt()).also { input.readFully(it) }
        val header = json.parseToJsonElement(headerBytes.decodeToString()).jsonObject
        val secKey = header["secKey"]?.jsonPrimitive?.content
        // A wrong key cannot name its upload; blame the only (or newest) pending one, as a TV would fail it.
        val pending = secKey?.let { pendingUploads.remove(it) }
            ?: pendingUploads.values.lastOrNull()?.also { pendingUploads.remove(it.key) }
            ?: return
        val current = behaviour
        when {
            current.refuseTransfer != null ->
                pending.session.sendError(pending.requestId, current.refuseTransfer, pending.requestData)

            current.stallTransfer -> delay(READ_TIMEOUT_MILLIS.toLong())

            else -> receiveBody(input, header, pending)
        }
    }

    private suspend fun receiveBody(input: DataInputStream, header: JsonObject, pending: PendingUpload) {
        val fileLength = header["fileLength"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1
        val bytes = readExactly(input, fileLength)
        val valid = header["secKey"]?.jsonPrimitive?.content == pending.key &&
            fileLength == pending.fileSize &&
            input.read() == -1
        if (bytes == null || !valid) {
            pending.session.sendError(pending.requestId, "-1", pending.requestData)
            return
        }
        val contentId = synchronized(this) { "MY_F%04d".format(nextContent++) }
        uploads += Upload(contentId, bytes, header["fileType"]?.jsonPrimitive?.content.orEmpty())
        library.photos += contentId
        library.dates[contentId] = pending.imageDate
        if (behaviour.confirmUploads) confirmUpload(contentId, pending)
        if (behaviour.silentAfterUpload) goSilent()
    }

    private suspend fun confirmUpload(contentId: String, pending: PendingUpload) {
        if (behaviour.sendImageReply) {
            pending.session.sendD2d(
                buildJsonObject {
                    put("event", "send_image")
                    put("request_id", pending.requestId)
                    put("content_id", contentId)
                    put("matte_id", "none")
                    put("portrait_matte_id", "none")
                    put("width", "3840")
                    put("height", "2160")
                },
            )
        }
        val imageAdded = buildJsonObject {
            put("event", "image_added")
            put("content_id", contentId)
            put("category_id", "MY-C0002")
            put("matte_id", "none")
            put("portrait_matte_id", "none")
            put("width", "3840")
            put("height", "2160")
        }
        val lateBy = behaviour.imageAddedDelayMillis
        if (lateBy > 0) {
            // The confirmation arrives after the client has moved on, as reported for some TVs.
            scope.launch {
                delay(lateBy)
                announced += contentId
                pending.session.sendD2d(imageAdded)
            }
        } else {
            announced += contentId
            pending.session.sendD2d(imageAdded)
        }
    }

    private fun readExactly(input: DataInputStream, length: Long): ByteArray? {
        if (length < 0 || length > MAX_UPLOAD_BYTES) return null
        val bytes = ByteArray(length.toInt())
        return try {
            input.readFully(bytes)
            bytes
        } catch (_: EOFException) {
            null
        }
    }

    // ---- REST ----

    private fun deviceInfoJson(): String {
        val isSupport = buildJsonObject {
            put("DMP_DRM_PLAYREADY", "false")
            put("remote_available", "true")
        }.toString()
        return buildJsonObject {
            put(
                "device",
                buildJsonObject {
                    put("FrameTVSupport", "true")
                    put("TokenAuthSupport", "true")
                    put("PowerState", behaviour.powerState)
                    put("model", "25_PTM_FTV")
                    put("modelName", "QN65LS03FAFXZA")
                    put("name", behaviour.name)
                    put("id", deviceId)
                    put("ip", advertisedHost)
                    put("resolution", "3840x2160")
                    put("OS", "Tizen")
                },
            )
            put("id", deviceId)
            put("isSupport", isSupport)
            put("name", behaviour.name)
            put("remote", "1.0")
            put("type", "Samsung SmartTV")
            put("version", "2.0.25")
            put("uri", "http://$advertisedHost:$httpPort/api/v2/")
            put("extra", buildJsonArray { add(JsonPrimitive("unused")) })
        }.toString()
    }

    companion object {
        private const val BACKLOG = 8
        private const val STOP_MILLIS = 500L
        private const val TOKEN_BASE = 11_112_222
        private const val KEY_LENGTH = 8
        private const val READ_TIMEOUT_MILLIS = 10_000
        private const val MAX_UPLOAD_BYTES = 64L * 1024 * 1024

        /** As a TV sends it, trailing newline included. */
        private const val TIME_OUT_FRAME = """{"event":"ms.channel.timeOut"}""" + "\n"
    }
}

// A new password per run for a keystore that lives for one test; nothing stored anywhere reads it.
private val STORE_PASSWORD = UUID.randomUUID().toString()

/** A TLS context with a fresh self-signed certificate made by the JDK's keytool, or null without one. */
internal fun selfSignedTlsContext(): SSLContext? = runCatching {
    val dir = File(System.getProperty("java.io.tmpdir"), "faketv-${UUID.randomUUID()}").apply { mkdirs() }
    val store = File(dir, "tv.p12")
    val keytool = File(System.getProperty("java.home"), "bin/keytool").path
    val process = ProcessBuilder(
        keytool, "-genkeypair", "-alias", "tv", "-keyalg", "RSA", "-keysize", "2048", "-validity", "2",
        "-dname", "CN=Fake Frame", "-storetype", "PKCS12", "-keystore", store.path,
        "-storepass", STORE_PASSWORD, "-keypass", STORE_PASSWORD,
    ).redirectErrorStream(true).start()
    process.inputStream.transferTo(java.io.OutputStream.nullOutputStream())
    check(process.waitFor() == 0)
    val keyStore = KeyStore.getInstance("PKCS12").apply {
        store.inputStream().use { load(it, STORE_PASSWORD.toCharArray()) }
    }
    dir.deleteRecursively()
    val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
        init(keyStore, STORE_PASSWORD.toCharArray())
    }
    SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
}.getOrNull()
