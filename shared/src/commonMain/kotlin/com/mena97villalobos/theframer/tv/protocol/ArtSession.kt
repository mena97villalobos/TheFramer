package com.mena97villalobos.theframer.tv.protocol

import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlin.concurrent.Volatile
import kotlin.time.Clock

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

/** The event that says a picture is in My Photos. */
private const val IMAGE_ADDED = "image_added"

/** An open art channel. Replies are matched on `request_id`, then `id`; pushed events have neither. */
internal class ArtSession(
    private val session: DefaultClientWebSocketSession,
    /** The TV's address, where the transfer sockets are opened too. */
    val host: String,
    private val d2d: D2dSender,
    val timeouts: FrameTvTimeouts,
    val newId: () -> String,
    val newConnectionId: () -> Long,
    val receiver: D2dReceiver = NoD2dReceiver,
) {
    /** The pictures that cannot be the next upload's. Reading the TV's list adds to it. */
    val known = KnownPictures()

    private val events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = INBOX_BUFFER)
    private val ended = CompletableDeferred<Unit>()

    /** True from the last bytes of an upload to its confirmation: only then can an `image_added` be that upload's. */
    @Volatile
    private var confirming = false

    @Volatile
    private var lastHeardMillis = nowMillis()

    init {
        session.launch {
            try {
                for (frame in session.incoming) {
                    lastHeardMillis = nowMillis()
                    val decoded = (frame as? Frame.Text)?.let { parseTvFrame(it.readText()) }
                    if (decoded is TvFrame.ArtMessage) take(decoded.message)
                }
            } finally {
                ended.complete(Unit)
                events.tryEmit(SessionEvent.Closed)
            }
        }
    }

    /**
     * Whether the TV said nothing for so long that it may be gone. By the wall clock, because Android's monotonic one
     * stands still while the phone sleeps; a clock that was set back counts as a long silence.
     */
    val isStale: Boolean
        get() = nowMillis() - lastHeardMillis !in 0..timeouts.idleMillis

    /** Suspends until this channel is over, whichever side ended it. */
    suspend fun awaitEnd() = ended.await()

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

    /**
     * Uploads a JPEG and returns the TV's content id for it. When the TV takes the picture and never says so, its list
     * is read to find it; [FrameTvException.UploadNotConfirmed] means it is not there either.
     */
    suspend fun upload(jpeg: ByteArray, imageDate: String, onProgress: (UploadProgress) -> Unit): String =
        withInbox { inbox ->
            val outgoing = sendImageRequest(newId(), jpeg.size.toLong(), imageDate, newConnectionId())
            onProgress(UploadProgress.Requesting)
            send(outgoing)
            val ready = inbox.awaitFor(outgoing, timeouts.readyToUseMillis) { it.event == "ready_to_use" }
                ?: throw FrameTvException.NoReply("send_image")
            val connection = parseConnInfo(ready, host)
                ?: throw FrameTvException.Protocol("ready_to_use has no conn_info")
            delay(timeouts.preSocketDelayMillis)
            try {
                transfer(connection, outgoing, jpeg, inbox, onProgress)
                onProgress(UploadProgress.Confirming)
                val added = inbox.awaitFor(outgoing, timeouts.imageAddedMillis, acceptIdless = true) { reply ->
                    val contentId = reply.string("content_id")
                    val stale = reply.correlationId == null && contentId != null && contentId in known
                    contentId != null && !stale && (reply.event == "send_image" || reply.event == IMAGE_ADDED)
                }
                val contentId = added?.string("content_id") ?: findUnconfirmed(imageDate)
                // Newer TVs answer the request first and announce the picture after. The reference libraries show a
                // picture only then, and so does this: before it, the TV may not know the id yet.
                if (added?.event == "send_image") {
                    inbox.awaitFor(outgoing, timeouts.settleMillis, acceptIdless = true) {
                        it.event == IMAGE_ADDED && it.string("content_id") == contentId
                    }
                }
                contentId?.also(known::add) ?: throw FrameTvException.UploadNotConfirmed()
            } finally {
                confirming = false
            }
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

    /** Hands [message] to whoever waits for it. A picture announced outside an upload is known from then on. */
    private suspend fun take(message: ArtReply) {
        if (!confirming && message.event == IMAGE_ADDED && message.correlationId == null) {
            message.string("content_id")?.let(known::add)
        }
        events.emit(SessionEvent.Reply(message))
    }

    /**
     * Sends the picture's bytes. A TV that refuses it half way (its storage is full, for one) closes the socket and
     * says why on the art channel, so that reason wins over the broken transfer.
     */
    private suspend fun transfer(
        connection: D2dConnection,
        request: ArtRequest,
        jpeg: ByteArray,
        inbox: ReceiveChannel<SessionEvent>,
        onProgress: (UploadProgress) -> Unit,
    ) {
        val total = jpeg.size.toLong()
        try {
            d2d.send(connection, d2dHeader(total, connection.key), jpeg) { sent ->
                // Set before the last chunk leaves: the TV can confirm as soon as it has that one.
                if (sent + D2D_CHUNK_BYTES >= total) confirming = true
                onProgress(UploadProgress.Transferring(sent, total))
            }
        } catch (broken: FrameTvException.TransferFailed) {
            inbox.awaitFor(request, timeouts.refusalMillis) { false }
            throw broken
        }
    }

    private suspend fun send(request: ArtRequest) {
        val sent = !ended.isCompleted && try {
            session.send(Frame.Text(request.toFrame()))
            true
        } catch (_: Exception) {
            // Ktor ends a closed session with a CancellationException of its own; only ours may pass on.
            currentCoroutineContext().ensureActive()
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

private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
