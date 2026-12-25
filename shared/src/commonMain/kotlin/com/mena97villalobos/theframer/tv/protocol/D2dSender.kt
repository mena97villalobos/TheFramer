package com.mena97villalobos.theframer.tv.protocol

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext

/** Sends one file over the TV's D2D upload socket: header frame, then the bytes, then close. */
internal fun interface D2dSender {
    /** Connects to [connection], writes [header] and [body], and reports the body bytes sent so far. */
    suspend fun send(connection: D2dConnection, header: ByteArray, body: ByteArray, onProgress: (Long) -> Unit)
}

/**
 * Wraps a connected TCP socket in TLS for a `secured` D2D connection. The TV's certificate is self-signed, so the
 * platform implementation turns certificate checks off for this socket only.
 */
internal fun interface SocketSecurer {
    /**
     * Returns [socket] wrapped in TLS. Its reading and writing run in [context], the scope of the whole transfer: the
     * caller limits the time of this call alone, and would wait for them if they ran inside it.
     */
    suspend fun secure(socket: Socket, context: CoroutineContext): Socket
}

/**
 * How long a transfer socket may take. A TV that goes to sleep closes nothing, so without these a transfer waits until
 * the phone's network stack gives up, and everything else that needs the TV waits behind it.
 */
internal data class D2dLimits(
    /** To connect, TLS included. */
    val connectMillis: Long = 10_000,
    /** For the next piece of the picture to leave. */
    val stallMillis: Long = 15_000,
    /** For the end of the picture: up to a megabyte is still buffered when the last piece was handed over. */
    val drainMillis: Long = 30_000,
    /** For all the files of one thumbnail transfer. */
    val receiveMillis: Long = 30_000,
)

/** How much of the picture is handed to the socket at once, and how often the progress is reported. */
internal const val D2D_CHUNK_BYTES = 64 * 1024
private const val CLOSE_WAIT_MILLIS = 5_000L

/** The ktor-network D2D sender: plain TCP, or TLS through [securer] when the TV says `secured`. */
internal class KtorD2dSender(private val securer: SocketSecurer, private val limits: D2dLimits = D2dLimits()) :
    D2dSender {
    override suspend fun send(
        connection: D2dConnection,
        header: ByteArray,
        body: ByteArray,
        onProgress: (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        SelectorManager(Dispatchers.IO).use { selector ->
            openD2d(selector, connection, securer, limits, coroutineContext).use { sockets ->
                writeAll(sockets.socket, header, body, onProgress)
                sockets.finish()
            }
        }
    }

    private suspend fun writeAll(socket: Socket, header: ByteArray, body: ByteArray, onProgress: (Long) -> Unit) {
        try {
            val output = ByteChannel(autoFlush = false)
            val writer = socket.attachForWriting(output)
            output.writeFully(header)
            var offset = 0
            onProgress(0)
            while (offset < body.size) {
                val end = minOf(offset + D2D_CHUNK_BYTES, body.size)
                withinLimit(limits.stallMillis) {
                    output.writeFully(body, offset, end)
                    output.flush()
                }
                offset = end
                onProgress(offset.toLong())
            }
            withinLimit(limits.drainMillis) {
                output.flushAndClose()
                // Wait until the socket (or the TLS encoder) has taken every byte, so closing cannot cut the tail off.
                writer.job.join()
            }
        } catch (e: Exception) {
            throw e.asTransferFailure()
        }
    }
}

/**
 * This failure as the user hears of it. Ktor may end a broken channel with a cancellation of its own, which nobody
 * would hear of; only the caller's own cancellation passes on as one.
 */
internal suspend fun Exception.asTransferFailure(): FrameTvException {
    currentCoroutineContext().ensureActive()
    return this as? FrameTvException ?: FrameTvException.TransferFailed().also { it.addSuppressed(this) }
}

/** The sockets of one transfer: [socket] is what to read and write, [plain] the TCP connection under it. */
internal class D2dSockets(val socket: Socket, private val plain: Socket) : AutoCloseable {
    private var ending = false

    /** Ends a transfer that went well: a TLS socket says goodbye and then closes the TCP one, so wait for that. */
    suspend fun finish() {
        end()
        withTimeoutOrNull(CLOSE_WAIT_MILLIS) { socket.socketContext.join() }
    }

    override fun close() {
        end()
        plain.close()
    }

    private fun end() {
        if (!ending) socket.close()
        ending = true
    }
}

/**
 * Opens the socket the TV named, in TLS when it says `secured`. Any failure, and a TV that does not answer in time, is
 * [FrameTvException.TransferFailed]. [context] is the whole transfer's, for the coroutines TLS runs in.
 */
internal suspend fun openD2d(
    selector: SelectorManager,
    connection: D2dConnection,
    securer: SocketSecurer,
    limits: D2dLimits,
    context: CoroutineContext,
): D2dSockets {
    var plain: Socket? = null
    try {
        return withinLimit(limits.connectMillis) {
            val tcp = aSocket(selector).tcp().connect(connection.ip, connection.port).also { plain = it }
            D2dSockets(if (connection.secured) securer.secure(tcp, context) else tcp, tcp)
        }
    } catch (e: Exception) {
        plain?.close()
        throw e.asTransferFailure()
    }
}

/**
 * Runs [block], or fails as [FrameTvException.TransferFailed] when it takes longer than [millis]. With `withTimeout`
 * the failure would be a cancellation, which the code around lets through, and nobody would hear of it.
 */
internal suspend fun <T : Any> withinLimit(millis: Long, block: suspend () -> T): T =
    withTimeoutOrNull(millis) { block() } ?: throw FrameTvException.TransferFailed()
