package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.MAX_PICTURE_BYTES
import com.mena97villalobos.theframer.core.PictureProblem
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

private const val CHUNK_BYTES = 64 * 1024
private const val PERCENT = 100

/** Not `remote-`, as in version 0.1.3 and before: those could keep a cut-off download, so their files are not read. */
private const val NAME_PREFIX = "whole-"

private const val UNREACHABLE = "The picture could not be downloaded. Check the connection and try again."
private const val REFUSED = "The museum did not send the picture. Try again in a moment."
private const val CUT_OFF = "The download was cut off. Try again."

/**
 * The museum pictures downloaded into [dir]. A picture is there whole or not at all: it is written under another name
 * first, and takes its own only when every byte arrived and [opens] says the phone can open it.
 */
internal class PictureDownloads(
    private val dir: File,
    private val http: HttpClient,
    private val maxBytes: Long = MAX_PICTURE_BYTES,
    private val opens: (File) -> Boolean,
) {
    private val locks = ConcurrentHashMap<String, Mutex>()

    /**
     * The file with the picture at [url], downloaded unless it is here already; [onProgress] gets the share that
     * arrived, when the server says how large the picture is. Throws a [PictureProblem].
     */
    suspend fun fetch(url: String, onProgress: (Float) -> Unit = {}): File =
        // A send and the editor may want the same picture at once: the second waits and finds the first one's file.
        locks.getOrPut(url) { Mutex() }.withLock {
            val file = fileFor(url)
            if (!opens(file)) download(url, file, onProgress)
            file
        }

    /** Forgets the file with the picture at [url], so the next [fetch] downloads it again. */
    fun discard(url: String) {
        fileFor(url).delete()
    }

    /** Deletes the pictures downloaded more than [maxAgeMillis] ago. */
    fun deleteOlderThan(maxAgeMillis: Long) {
        val old = filesOlderThan(dir.storedFiles(), System.currentTimeMillis(), maxAgeMillis)
        old.forEach { File(dir, it.name).delete() }
    }

    private fun fileFor(url: String): File = File(dir, NAME_PREFIX + sha256(url))

    private suspend fun download(url: String, file: File, onProgress: (Float) -> Unit) {
        dir.mkdirs()
        val part = File(dir, file.name + PART_SUFFIX)
        var answered = false
        try {
            http.prepareGet(url).execute { response ->
                answered = true
                response.saveTo(part, maxBytes, onProgress)
            }
            val problem = when {
                // Also a web page sent in the picture's place. The content type would not tell: some museums send real
                // pictures as application/octet-stream.
                !opens(part) -> NOT_A_PICTURE

                !part.renameTo(file) -> NO_ROOM

                else -> null
            }
            if (problem != null) throw PictureProblem(problem)
        } catch (lost: IOException) {
            throw PictureProblem(if (answered) CUT_OFF else UNREACHABLE, lost)
        } finally {
            part.delete()
        }
    }
}

/** Writes the whole body to [part], unless it is larger than [maxBytes]. */
private suspend fun HttpResponse.saveTo(part: File, maxBytes: Long, onProgress: (Float) -> Unit) {
    if (!status.isSuccess()) throw PictureProblem(REFUSED)
    // Absent when the server does not say, and when the body was compressed on the way.
    val expected = contentLength()?.takeIf { it > 0 }
    val body = bodyAsChannel()
    val received = storing { part.outputStream() }.use { output ->
        body.copyInto(output) { count ->
            requireSize(count, maxBytes)
            if (expected != null) onProgress((count * PERCENT / expected).toFloat() / PERCENT)
        }
    }
    currentCoroutineContext().ensureActive()
    // A connection lost on the way can end the body like a complete one, so what is here has to be checked.
    val lost = body.closedCause
    if (lost != null || (expected != null && received != expected)) throw PictureProblem(CUT_OFF, lost)
}

private fun requireSize(bytes: Long, maxBytes: Long) {
    if (bytes > maxBytes) throw PictureProblem(TOO_LARGE)
}

/** Copies this channel to [output] and returns how many bytes that was, telling [onCount] after each piece. */
private suspend fun ByteReadChannel.copyInto(output: OutputStream, onCount: (Long) -> Unit): Long {
    val piece = ByteArray(CHUNK_BYTES)
    var copied = 0L
    while (true) {
        val count = readAvailable(piece)
        if (count < 0) return copied
        storing { output.write(piece, 0, count) }
        copied += count
        onCount(copied)
    }
}

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }
