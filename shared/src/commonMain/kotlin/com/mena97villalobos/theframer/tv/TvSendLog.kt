package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.TextStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray

/** A picture this app put on the TV with the id [tvKey]: the TV's [contentId] for it and the export it came from. */
@Serializable
internal data class SentPicture(
    val tvKey: String,
    val contentId: String,
    val path: String,
    val title: String? = null,
    val artist: String? = null,
)

private const val SENDS_KEPT = 500
private val sendsJson = Json { ignoreUnknownKeys = true }

/**
 * The pictures this app sent, newest first, kept in [store]. It gives the pictures on the TV their names, and lets a
 * second send of the same export show the copy the TV already has.
 */
internal class TvSendLog(private val store: TextStore) {
    private val lock = Mutex()
    private var sent: List<SentPicture>? = null

    /** The TV's id for the export at [path], when it was sent to that TV before. */
    suspend fun contentId(tvKey: String, path: String): String? =
        all().firstOrNull { it.tvKey == tvKey && it.path == path }?.contentId

    /** What was sent to the TV [tvKey], by content id. */
    suspend fun sentTo(tvKey: String): Map<String, SentPicture> =
        all().filter { it.tvKey == tvKey }.associateBy { it.contentId }

    /** Notes [picture]; it replaces what was noted for the same export or the same id on that TV. */
    suspend fun add(picture: SentPicture) = change { before ->
        val others = before.filterNot {
            it.tvKey == picture.tvKey && (it.contentId == picture.contentId || it.path == picture.path)
        }
        (listOf(picture) + others).take(SENDS_KEPT)
    }

    /** Drops what the TV [tvKey] does not have any more. */
    suspend fun remove(tvKey: String, contentIds: Set<String>) = change { before ->
        before.filterNot { it.tvKey == tvKey && it.contentId in contentIds }
    }

    private suspend fun all(): List<SentPicture> = lock.withLock { loaded() }

    private suspend fun change(edit: (List<SentPicture>) -> List<SentPicture>) = lock.withLock {
        val after = edit(loaded())
        sent = after
        // What is lost with a failed write is a name and a shortcut, so the send itself goes on.
        runCatchingTv { store.write(sendsJson.encodeToString(after)) }
        Unit
    }

    private suspend fun loaded(): List<SentPicture> =
        sent ?: store.read()?.let(::decodeSends).orEmpty().also { sent = it }
}

/** The entries in [text], leaving out any that cannot be read. */
internal fun decodeSends(text: String): List<SentPicture> {
    val entries = runCatchingTv { sendsJson.parseToJsonElement(text) as JsonArray }.getOrNull().orEmpty()
    return entries.mapNotNull { entry ->
        runCatchingTv { sendsJson.decodeFromJsonElement(SentPicture.serializer(), entry) }.getOrNull()
    }
}
