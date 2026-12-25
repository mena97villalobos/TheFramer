package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtCategory
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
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

    /** Unticks [paths]: the TV has them, so there is nothing to send. */
    fun leaveOut(paths: Set<String>) = mutableState.update { it.copy(selected = it.selected - paths) }

    /** Whether each sent picture also goes into My picks. */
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
            val placed = mutableListOf<PlacedPicture>()
            var failure: Throwable? = null
            for ((index, export) in chosen.withIndex()) {
                val result = sendOne(export, index, chosen.size, start.addToSlideshow)
                failure = if (result == null) NothingToSendTo() else result.exceptionOrNull()
                if (failure != null) break
                result?.getOrNull()?.let { placed += it }
                mutableState.update { it.copy(selected = it.selected - export.path) }
            }
            val missing = if (start.addToSlideshow) missingFromPicks(placed.map { it.contentId }) else 0
            mutableState.update {
                it.copy(progress = null, notice = batchNotice(placed, chosen.size, missing, failure))
            }
            sending = null
            onSend()
        }
    }

    /** Sends one export and returns where it is on the TV; My picks are checked afterwards, not here. */
    private suspend fun sendOne(
        export: KeptExport,
        index: Int,
        total: Int,
        addToSlideshow: Boolean,
    ): Result<PlacedPicture>? {
        val report: (Float?) -> Unit = { fraction ->
            mutableState.update { it.copy(progress = BatchProgress(index + 1, total, fraction)) }
        }
        report(null)
        return access.withSession(ConnectMode.Quiet) { connection ->
            val picture = OutgoingPicture(export.path, export.title, export.artist)
            val placed = sender.place(connection, picture, toShow = false, report)
            // A refused or silent favourite must not undo the upload, so its failure is not passed on.
            if (addToSlideshow) {
                runCatchingTv { connection.session.setFavourite(placed.contentId, favourite = true) }
                    .onFailure { logTvFailure("Adding to My picks failed", it) }
            }
            placed
        }
    }

    /**
     * How many of [ids] are not in Favourites, read from the TV's list: a TV may take `change_favorite` without a
     * reply, or answer and not do it. [UNCHECKED] when the list could not be read.
     */
    private suspend fun missingFromPicks(ids: List<String>): Int {
        if (ids.isEmpty()) return 0
        val list = access.withSession { it.session.contentList() }?.getOrNull()
        val favourites = list?.filter { it.categoryId == ArtCategory.FAVOURITES }?.map { it.contentId }?.toSet()
        return favourites?.let { picks -> ids.count { it !in picks } } ?: UNCHECKED
    }
}

/** The TV was forgotten while pictures were on their way to it. */
private class NothingToSendTo : Exception()

private const val UNCHECKED = -1

/**
 * What to say after a batch of [total]: [placed] are on the TV now, [missing] of them did not go into My picks, and
 * [failure] ended it early. A picture the TV had before was not sent, so it is not counted as sent.
 */
internal fun batchNotice(placed: List<PlacedPicture>, total: Int, missing: Int, failure: Throwable?): TvNotice {
    val sent = placed.count { it.placement == Placement.Uploaded }
    val there = placed.size - sent
    if (failure != null) {
        val some = "Sent $sent of ${pictureCount(total - there)}, then stopped."
        val before = if (sent == 0) "Nothing was sent." else some
        return TvNotice("$before ${failure.batchMessage()}", NoticeTone.Failed)
    }
    val known = when {
        there == 0 -> null
        sent > 0 -> "$there ${if (there == 1) "was" else "were"} on the TV already"
        there == 1 -> "It was on the TV already"
        else -> "They were all on the TV already"
    }
    val picks = when {
        missing == UNCHECKED -> "Could not check that they are in My picks"
        missing > 0 -> "$missing did not go into My picks"
        else -> null
    }
    val said = listOfNotNull("Sent ${pictureCount(sent)}".takeIf { sent > 0 }, known, picks)
    return TvNotice(
        message = said.singleOrNull() ?: said.joinToString(" ") { "$it." },
        tone = if (picks == null) NoticeTone.Done else NoticeTone.Unsure,
    )
}

/** The ones that did not go are still ticked, so what to do about a full TV is about all of them. */
private fun Throwable.batchMessage(): String = if (this is FrameTvException.TvError && meansFull) {
    "The TV is full. Delete some pictures there, then send the rest."
} else {
    userMessage()
}
