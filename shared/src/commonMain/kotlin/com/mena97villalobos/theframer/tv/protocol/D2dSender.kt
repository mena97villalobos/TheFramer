package com.mena97villalobos.theframer.tv.protocol

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    /** Returns [socket] wrapped in TLS. */
    suspend fun secure(socket: Socket, host: String): Socket
}

private const val CHUNK_BYTES = 64 * 1024
private const val CLOSE_WAIT_MILLIS = 5_000L

/** The ktor-network D2D sender: plain TCP, or TLS through [securer] when the TV says `secured`. */
internal class KtorD2dSender(private val securer: SocketSecurer) : D2dSender {
    override suspend fun send(
        connection: D2dConnection,
        header: ByteArray,
        body: ByteArray,
        onProgress: (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        SelectorManager(Dispatchers.IO).use { selector ->
            val plain = connectD2d(selector, connection)
            val socket = if (connection.secured) secureD2d(securer, plain, connection.ip) else plain
            try {
                writeAll(socket, header, body, onProgress)
            } finally {
                // A TLS socket sends close_notify and then closes the TCP socket; wait for that before letting go.
                socket.close()
                withTimeoutOrNull(CLOSE_WAIT_MILLIS) { socket.socketContext.join() }
                plain.close()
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
                val end = minOf(offset + CHUNK_BYTES, body.size)
                output.writeFully(body, offset, end)
                output.flush()
                offset = end
                onProgress(offset.toLong())
            }
            output.flushAndClose()
            // Wait until the socket (or the TLS encoder) has taken every byte, so closing cannot cut the tail off.
            writer.job.join()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw FrameTvException.TransferFailed().apply { addSuppressed(e) }
        }
    }
}

/** Opens the TCP socket the TV named; any failure is [FrameTvException.TransferFailed]. */
internal suspend fun connectD2d(selector: SelectorManager, connection: D2dConnection): Socket = try {
    aSocket(selector).tcp().connect(connection.ip, connection.port)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    throw FrameTvException.TransferFailed().apply { addSuppressed(e) }
}

/** Wraps [socket] in TLS through [securer]; closes it and throws [FrameTvException.TransferFailed] on failure. */
internal suspend fun secureD2d(securer: SocketSecurer, socket: Socket, host: String): Socket = try {
    securer.secure(socket, host)
} catch (e: CancellationException) {
    socket.close()
    throw e
} catch (e: Exception) {
    socket.close()
    throw FrameTvException.TransferFailed().apply { addSuppressed(e) }
}
