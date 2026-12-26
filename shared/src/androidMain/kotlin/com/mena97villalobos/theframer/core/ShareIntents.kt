package com.mena97villalobos.theframer.core

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import com.mena97villalobos.theframer.fit.TOO_LARGE
import com.mena97villalobos.theframer.fit.catchingFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

private const val SHARED_DIR = "shared-pictures"
private const val COPY_MAX_AGE_MILLIS = 24L * 60 * 60 * 1000
private const val ONLY_PICTURES = "TheFramer can only open pictures."

/** What an intent asks for, before anything is read. */
internal sealed interface ShareRequest {
    /** Not a share: opened from the launcher, for one. */
    data object None : ShareRequest

    /** One picture at [uri], another app's `content://` address. */
    data class Picture(val uri: String) : ShareRequest

    /** A share the app does not take; [reason] is a sentence for the user. */
    data class Refused(val reason: String) : ShareRequest
}

/** What an intent with this [action], carrying these [streams], asks for. */
internal fun shareRequest(action: String?, streams: List<String>): ShareRequest = when {
    action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE -> ShareRequest.None

    streams.size > 1 -> ShareRequest.Refused("TheFramer can only open one picture at a time.")

    // Only content://: with a file:// address another app would choose which file this one reads, its private ones too.
    streams.singleOrNull()?.startsWith("content://") == true -> ShareRequest.Picture(streams.single())

    else -> ShareRequest.Refused(ONLY_PICTURES)
}

/**
 * Takes in the picture [intent] shares, if it shares one. The copy starts at once, because the permission to read
 * another app's picture ends with the activity it was given to.
 */
fun receiveShare(intent: Intent) {
    when (val request = shareRequest(intent.action, intent.streams())) {
        ShareRequest.None -> Unit
        is ShareRequest.Refused -> shareInbox.refuse(request.reason)
        is ShareRequest.Picture -> shareInbox.receive { copyShared(Uri.parse(request.uri)) }
    }
}

/** The addresses [Intent.EXTRA_STREAM] holds; none when another app put something else there. */
private fun Intent.streams(): List<String> = catchingFailure {
    if (action == Intent.ACTION_SEND_MULTIPLE) {
        getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    } else {
        listOfNotNull(getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
    }
}.getOrDefault(emptyList()).map { it.toString() }

/**
 * Deletes the copies of pictures shared more than a day ago, in the background. Not for a restored app: its editor may
 * be open on one of them.
 */
fun deleteOldShares() {
    CoroutineScope(Dispatchers.IO).launch { deleteOldCopies() }
}

private fun sharedDir(): File = File(AndroidAppContext.get().cacheDir, SHARED_DIR)

private fun deleteOldCopies() {
    val oldest = System.currentTimeMillis() - COPY_MAX_AGE_MILLIS
    sharedDir().listFiles().orEmpty().filter { it.lastModified() < oldest }.forEach { it.delete() }
}

/** Copies the picture at [uri] into the cache. */
private suspend fun copyShared(uri: Uri): ImageSource.Local = withContext(Dispatchers.IO) {
    deleteOldCopies()
    val resolver = AndroidAppContext.get().contentResolver
    val copy = copyPicture(sharedDir(), open = { resolver.openInputStream(uri) }, isPicture = ::isPicture)
    ImageSource.Local(Uri.fromFile(copy).toString())
}

private fun isPicture(file: File): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    return bounds.outWidth > 0 && bounds.outHeight > 0
}

/**
 * Copies what [open] gives into a new file in [dir]. No file stays behind when it is no picture, when it is larger than
 * [maxBytes], when reading fails, or when the user gave up on it: a picture that is still in the cloud can take
 * minutes, so that is looked at between two pieces and not only at the end.
 */
internal suspend fun copyPicture(
    dir: File,
    open: () -> InputStream?,
    maxBytes: Long = MAX_PICTURE_BYTES,
    isPicture: (File) -> Boolean,
): File {
    val copy = File(dir.apply { mkdirs() }, "shared-${System.currentTimeMillis()}")
    try {
        val stream = checkNotNull(open()) { "Nothing to read at the address." }
        stream.use { input -> copy.outputStream().use { output -> input.copyWhileWanted(output, maxBytes) } }
        if (!isPicture(copy)) throw PictureProblem(ONLY_PICTURES)
        currentCoroutineContext().ensureActive()
    } catch (failure: Exception) {
        copy.delete()
        throw failure
    }
    return copy
}

private suspend fun InputStream.copyWhileWanted(output: OutputStream, maxBytes: Long) {
    val piece = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    var size = read(piece)
    while (size >= 0) {
        currentCoroutineContext().ensureActive()
        copied += size
        if (copied > maxBytes) throw PictureProblem(TOO_LARGE)
        output.write(piece, 0, size)
        size = read(piece)
    }
}
