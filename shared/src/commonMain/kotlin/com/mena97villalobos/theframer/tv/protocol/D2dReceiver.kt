package com.mena97villalobos.theframer.tv.protocol

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.openReadChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readByteArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Receives the files the TV sends over a D2D socket (thumbnails), keyed by the header's `fileID`. */
internal fun interface D2dReceiver {
    /**
     * Connects to [connection] and reads at most [maxFiles] files. Each is a 4-byte big-endian header length, the
     * header JSON, then the bytes. Reading stops after the file the header calls the last, or when the TV closes the
     * socket early: it leaves out pictures it has no thumbnail for.
     */
    suspend fun receive(connection: D2dConnection, maxFiles: Int): Map<String, ByteArray>
}

/** For a client that never asks for thumbnails (tests of the upload path). */
internal val NoD2dReceiver = D2dReceiver { _, _ -> throw FrameTvException.TransferFailed() }

private const val HEADER_LENGTH_BYTES = 4
private const val BITS_PER_BYTE = 8
private const val BYTE_MASK = 0xFF
private const val MAX_HEADER_BYTES = 64 * 1024
private const val MAX_FILE_BYTES = 16L * 1024 * 1024
private const val RECEIVE_TIMEOUT_MILLIS = 30_000L

/** The ktor-network receiver: plain TCP, or TLS through [securer] when the TV says `secured`. */
internal class KtorD2dReceiver(
    private val securer: SocketSecurer,
    private val timeoutMillis: Long = RECEIVE_TIMEOUT_MILLIS,
) : D2dReceiver {
    override suspend fun receive(connection: D2dConnection, maxFiles: Int): Map<String, ByteArray> =
        withContext(Dispatchers.IO) {
            SelectorManager(Dispatchers.IO).use { selector ->
                val plain = connectD2d(selector, connection)
                val socket = if (connection.secured) secureD2d(securer, plain, connection.ip) else plain
                try {
                    withTimeoutOrNull(timeoutMillis) { readFiles(socket.openReadChannel(), maxFiles) }
                        ?: throw FrameTvException.TransferFailed()
                } finally {
                    socket.close()
                    plain.close()
                }
            }
        }
}

/** Reads files from [channel] until the last one, [maxFiles], or the end of the stream. */
internal suspend fun readFiles(channel: ByteReadChannel, maxFiles: Int): Map<String, ByteArray> {
    val files = LinkedHashMap<String, ByteArray>()
    try {
        var last = false
        while (!last && files.size < maxFiles && !channel.exhausted()) {
            val header = readHeader(channel)
            files[header.fileId] = channel.readByteArray(header.length.toInt())
            last = header.num + 1 >= header.total
        }
    } catch (e: Exception) {
        // The stream broke inside a file: keep what arrived whole, as the TV may stop early.
        val passOn = e is CancellationException || e is FrameTvException
        if (passOn || files.isEmpty()) {
            throw if (passOn) e else FrameTvException.TransferFailed().apply { addSuppressed(e) }
        }
    }
    return files
}

private suspend fun readHeader(channel: ByteReadChannel): D2dFileHeader {
    val prefix = channel.readByteArray(HEADER_LENGTH_BYTES)
    val length = prefix.fold(0) { value, byte -> (value shl BITS_PER_BYTE) or (byte.toInt() and BYTE_MASK) }
    val header = if (length in 1..MAX_HEADER_BYTES) {
        parseD2dFileHeader(channel.readByteArray(length).decodeToString())
    } else {
        null
    }
    return header?.takeIf { it.length in 0..MAX_FILE_BYTES }
        ?: throw FrameTvException.Protocol("unreadable thumbnail header ($length bytes)")
}
