package com.mena97villalobos.theframer.tv.protocol

import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement

/** Upload stages, for the progress display. */
internal sealed interface UploadProgress {
    /** `send_image` sent; waiting for the TV to open its upload socket. */
    data object Requesting : UploadProgress

    /** Bytes written to the upload socket so far. */
    data class Transferring(val sent: Long, val total: Long) : UploadProgress

    /** All bytes sent; waiting for the TV to confirm the new picture. */
    data object Confirming : UploadProgress
}

/** What came of `select_image`: some TVs never answer it, so silence is not a failure. */
internal enum class SelectOutcome { Confirmed, SentNotConfirmed }

private sealed interface SessionEvent {
    data class Reply(val reply: ArtReply) : SessionEvent
    data object Closed : SessionEvent
}

private const val INBOX_BUFFER = 256

/** An open art channel. Replies are matched on `request_id`, then `id`; pushed events have neither. */
internal class ArtSession(
    private val session: DefaultClientWebSocketSession,
    private val d2d: D2dSender,
    val timeouts: FrameTvTimeouts,
    val newId: () -> String,
    val newConnectionId: () -> Long,
    val receiver: D2dReceiver = NoD2dReceiver,
) {
    /** Content ids this session's uploads returned, so a late `image_added` is not taken for the next upload's. */
    private val uploadedIds = mutableSetOf<String>()

    private val events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = INBOX_BUFFER)

    @kotlin.concurrent.Volatile
    private var closed = false

    init {
        session.launch {
            try {
                for (frame in session.incoming) {
                    val decoded = (frame as? Frame.Text)?.let { parseTvFrame(it.readText()) }
                    if (decoded is TvFrame.ArtMessage) events.emit(SessionEvent.Reply(decoded.message))
                }
            } finally {
                closed = true
                events.tryEmit(SessionEvent.Closed)
            }
        }
    }

    /** Sends [request] with [fields] and returns the reply carrying its id, or null when the TV stays silent. */
    suspend fun request(
        request: String,
        fields: Map<String, JsonElement> = emptyMap(),
        timeoutMillis: Long = timeouts.requestMillis,
    ): ArtReply? = withInbox { inbox ->
        val outgoing = artRequest(request, newId(), fields)
        send(outgoing)
        inbox.awaitFor(outgoing, timeoutMillis) { true }
    }

    /** The art API version: `api_version` (2022 and later), then `get_api_version` (2021 and earlier). */
    suspend fun apiVersion(): String? {
        val modern = try {
            request("api_version")
        } catch (e: FrameTvException.TvError) {
            if (e.code.trim() != "-9") throw e
            null
        }
        return modern?.string("version") ?: request("get_api_version")?.string("version")
    }

    /** `"on"` or `"off"`, or null when the TV does not answer. */
    suspend fun artModeStatus(): String? = request("get_artmode_status")?.string("value")

    /** Uploads a JPEG and returns the TV's content id for it. */
    suspend fun upload(jpeg: ByteArray, imageDate: String, onProgress: (UploadProgress) -> Unit): String =
        withInbox { inbox ->
            val outgoing = sendImageRequest(newId(), jpeg.size.toLong(), imageDate, newConnectionId())
            onProgress(UploadProgress.Requesting)
            send(outgoing)
            val ready = inbox.awaitFor(outgoing, timeouts.readyToUseMillis) { it.event == "ready_to_use" }
                ?: throw FrameTvException.NoReply("send_image")
            val connection = parseConnInfo(ready) ?: throw FrameTvException.Protocol("ready_to_use has no conn_info")
            delay(timeouts.preSocketDelayMillis)
            d2d.send(connection, d2dHeader(jpeg.size.toLong(), connection.key), jpeg) { sent ->
                onProgress(UploadProgress.Transferring(sent, jpeg.size.toLong()))
            }
            onProgress(UploadProgress.Confirming)
            val added = inbox.awaitFor(outgoing, timeouts.imageAddedMillis, acceptIdless = true) { reply ->
                val contentId = reply.string("content_id")
                // An id-less image_added for a picture already returned is a late echo of an earlier upload.
                val stale = reply.correlationId == null && contentId in uploadedIds
                contentId != null && !stale && (reply.event == "send_image" || reply.event == "image_added")
            } ?: throw FrameTvException.NoReply("image_added")
            val contentId = added.string("content_id") ?: throw FrameTvException.Protocol("no content_id")
            uploadedIds += contentId
            contentId
        }

    /** Shows [contentId] on the TV. A missing reply is [SelectOutcome.SentNotConfirmed]. */
    suspend fun select(contentId: String): SelectOutcome = withInbox { inbox ->
        val outgoing = selectImageRequest(newId(), contentId)
        send(outgoing)
        val reply = inbox.awaitFor(outgoing, timeouts.selectMillis) { true }
        if (reply == null) SelectOutcome.SentNotConfirmed else SelectOutcome.Confirmed
    }

    /** Closes the art channel. */
    suspend fun close() {
        session.closeQuietly()
    }

    private suspend fun send(request: ArtRequest) {
        val sent = !closed && try {
            session.send(Frame.Text(request.toFrame()))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!sent) throw FrameTvException.ConnectionLost()
    }

    /** Subscribes before [block] sends anything, so no reply can slip past between send and wait. */
    private suspend fun <T> withInbox(block: suspend (ReceiveChannel<SessionEvent>) -> T): T = coroutineScope {
        val inbox = Channel<SessionEvent>(Channel.UNLIMITED)
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { events.collect { inbox.send(it) } }
        try {
            block(inbox)
        } finally {
            collector.cancel()
            inbox.close()
        }
    }

    /**
     * Waits for a reply to [request] that [matches]. An `error` with the request's id throws
     * [FrameTvException.TvError]. With [acceptIdless], replies with no id at all are offered to [matches] too.
     */
    private suspend fun ReceiveChannel<SessionEvent>.awaitFor(
        request: ArtRequest,
        timeoutMillis: Long,
        acceptIdless: Boolean = false,
        matches: (ArtReply) -> Boolean,
    ): ArtReply? = withTimeoutOrNull(timeoutMillis) {
        var found: ArtReply? = null
        while (found == null) {
            when (val event = receive()) {
                SessionEvent.Closed -> throw FrameTvException.ConnectionLost()

                is SessionEvent.Reply -> found = event.reply.takeIf { reply ->
                    val id = reply.correlationId
                    val ours = id == request.id
                    val errorCode = reply.errorCode
                    if (ours && errorCode != null) throw FrameTvException.TvError(request.name, errorCode)
                    (ours || (acceptIdless && id == null)) && matches(reply)
                }
            }
        }
        found
    }
}
