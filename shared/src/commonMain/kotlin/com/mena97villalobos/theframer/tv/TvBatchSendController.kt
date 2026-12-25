package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtCategory
import com.mena97villalobos.theframer.tv.protocol.contentList
import com.mena97villalobos.theframer.tv.protocol.setFavourite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Sends several kept exports to the TV in one go, optionally adding each to the slideshow. */
internal class TvBatchSendController(
    private val access: TvSessionAccess,
    private val sender: TvPictureSender,
    private val platform: TvPlatform,
    private val scope: CoroutineScope,
    private val onSend: () -> Unit,
) {
    private val mutableState = MutableStateFlow(TvBatchState())
    private var sending: Job? = null

    /** What can be sent, what is ticked, and how far a send is. */
    val state: StateFlow<TvBatchState> = mutableState.asStateFlow()

    /** Lists the exports kept on the phone. */
    fun loadExports() {
        scope.launch {
            val exports = runCatchingTv { platform.keptExports() }.getOrDefault(emptyList())
            mutableState.update { state ->
                val paths = exports.map { it.path }.toSet()
                state.copy(exports = exports, selected = state.selected intersect paths)
            }
        }
    }

    /** Ticks [path], or unticks it. */
    fun toggle(path: String) = mutableState.update { state ->
        val selected = if (path in state.selected) state.selected - path else state.selected + path
        state.copy(selected = selected, notice = null)
    }

    /** Whether each sent picture also goes into the slideshow. */
    fun setAddToSlideshow(add: Boolean) = mutableState.update { it.copy(addToSlideshow = add) }

    /** Takes the result line away once it was read. */
    fun clearNotice() = mutableState.update { it.copy(notice = null) }

    /** Stops after what is on the TV already; the rest stays ticked. */
    fun cancel() {
        sending?.cancel()
        mutableState.update { it.copy(progress = null) }
        if (sending != null) onSend()
        sending = null
    }

    /** Sends the ticked exports one after another, oldest first, so they land on the TV in the order made. */
    fun sendSelected() {
        val start = mutableState.value
        val chosen = start.exports.filter { it.path in start.selected }.sortedBy { it.savedAtMillis }
        if (chosen.isEmpty() || start.progress != null) return
        mutableState.update { it.copy(progress = BatchProgress(1, chosen.size, null), notice = null) }
        sending = scope.launch {
            val sent = mutableListOf<String>()
            var failure: Throwable? = null
            for ((index, export) in chosen.withIndex()) {
                val result = sendOne(export, index, chosen.size, start.addToSlideshow)
                failure = if (result == null) NothingToSendTo() else result.exceptionOrNull()
                if (failure != null) break
                result?.getOrNull()?.let { sent += it }
                mutableState.update { it.copy(selected = it.selected - export.path) }
            }
            val missing = if (start.addToSlideshow) missingFromSlideshow(sent) else 0
            mutableState.update {
                it.copy(progress = null, notice = batchNotice(sent.size, chosen.size, missing, failure))
            }
            sending = null
            onSend()
        }
    }

    /** Sends one export and returns its content id; the slideshow is checked afterwards, not here. */
    private suspend fun sendOne(export: KeptExport, index: Int, total: Int, addToSlideshow: Boolean): Result<String>? {
        val report: (Float?) -> Unit = { fraction ->
            mutableState.update { it.copy(progress = BatchProgress(index + 1, total, fraction)) }
        }
        report(null)
        return access.withSession(ConnectMode.Quiet) { connection ->
            val picture = OutgoingPicture(export.path, export.title, export.artist)
            val placed = sender.place(connection, picture, toShow = false, report)
            // A refused or silent favourite must not undo the upload, so its failure is not passed on.
            if (addToSlideshow) runCatchingTv { connection.session.setFavourite(placed.contentId, favourite = true) }
            placed.contentId
        }
    }

    /**
     * How many of [ids] are not in Favourites, read from the TV's list: a TV may take `change_favorite` without a
     * reply, or answer and not do it. [UNCHECKED] when the list could not be read.
     */
    private suspend fun missingFromSlideshow(ids: List<String>): Int {
        if (ids.isEmpty()) return 0
        val list = access.withSession { it.session.contentList() }?.getOrNull()
        val favourites = list?.filter { it.categoryId == ArtCategory.FAVOURITES }?.map { it.contentId }?.toSet()
        return favourites?.let { inSlideshow -> ids.count { it !in inSlideshow } } ?: UNCHECKED
    }
}

/** The TV was forgotten while pictures were on their way to it. */
private class NothingToSendTo : Exception()

private const val UNCHECKED = -1

private fun batchNotice(sent: Int, total: Int, missing: Int, failure: Throwable?): TvNotice = when {
    failure != null -> {
        val before = if (sent == 0) "Nothing was sent." else "Sent $sent of ${pictureCount(total)}, then stopped."
        TvNotice("$before ${failure.userMessage()}", NoticeTone.Failed)
    }

    missing == UNCHECKED ->
        TvNotice("Sent ${pictureCount(sent)}. Could not check that they are in the slideshow.", NoticeTone.Unsure)

    missing > 0 -> TvNotice("Sent ${pictureCount(sent)}. $missing did not go into the slideshow.", NoticeTone.Unsure)

    else -> TvNotice("Sent ${pictureCount(sent)}", NoticeTone.Done)
}
