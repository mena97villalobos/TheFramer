package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.UploadProgress
import com.mena97villalobos.theframer.tv.protocol.contentList
import com.mena97villalobos.theframer.tv.protocol.setFavourite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Sends several kept exports to the TV in one go, optionally adding each to the picked slideshow. */
internal class TvBatchSendController(
    private val access: TvSessionAccess,
    private val platform: TvPlatform,
    private val scope: CoroutineScope,
    private val onSent: () -> Unit,
) {
    private val mutableState = MutableStateFlow(TvBatchState())

    /** The section state. */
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
    fun toggle(path: String) {
        mutableState.update { state ->
            val selected = if (path in state.selected) state.selected - path else state.selected + path
            state.copy(selected = selected, notice = null)
        }
    }

    /** Whether each sent picture also goes into the picked slideshow. */
    fun setAddToSlideshow(add: Boolean) {
        mutableState.update { it.copy(addToSlideshow = add) }
    }

    /** Uploads the ticked exports one after another, oldest first, so they land on the TV in the order made. */
    fun sendSelected() {
        val start = mutableState.value
        val chosen = start.exports.filter { it.path in start.selected }.sortedBy { it.savedAtMillis }
        if (chosen.isEmpty() || start.progress != null) return
        mutableState.update { it.copy(progress = BatchProgress(1, chosen.size, null), notice = null) }
        scope.launch {
            val sentIds = mutableListOf<String>()
            var failure: Throwable? = null
            for ((index, export) in chosen.withIndex()) {
                val result = sendOne(export, index, chosen.size, start.addToSlideshow)
                if (result == null || result.isFailure) {
                    failure = result?.exceptionOrNull()
                    break
                }
                sentIds += result.getOrThrow()
                mutableState.update { it.copy(selected = it.selected - export.path) }
            }
            val unfavoured = if (start.addToSlideshow) missingFromSlideshow(sentIds) else 0
            mutableState.update {
                it.copy(progress = null, notice = batchNotice(sentIds.size, chosen.size, unfavoured, failure))
            }
            if (sentIds.isNotEmpty()) onSent()
        }
    }

    /** Uploads one export and returns its content id; the favourite is checked afterwards, not here. */
    private suspend fun sendOne(export: KeptExport, index: Int, total: Int, addToSlideshow: Boolean): Result<String>? {
        mutableState.update { it.copy(progress = BatchProgress(index + 1, total, null)) }
        return access.withSession { session, _ ->
            val bytes = platform.readImage(export.path)
            val contentId = session.upload(bytes, platform.imageDateNow()) { progress ->
                mutableState.update { it.copy(progress = BatchProgress(index + 1, total, progress.fraction())) }
            }
            // A refused or silent favourite must not undo the upload, so its failure is not passed on.
            if (addToSlideshow) runCatchingTv { session.setFavourite(contentId, favourite = true) }
            contentId
        }
    }

    /**
     * How many of [ids] are not in Favourites, read from the TV's list: a TV may take `change_favorite` without a
     * reply, or answer and not do it. -1 when the list could not be read.
     */
    private suspend fun missingFromSlideshow(ids: List<String>): Int {
        if (ids.isEmpty()) return 0
        val pictures = access.withSession { session, _ -> myPhotos(session.contentList()) }?.getOrNull()
        val inSlideshow = pictures?.filter { it.inSlideshow }?.map { it.contentId }?.toSet()
        return inSlideshow?.let { favourites -> ids.count { it !in favourites } } ?: UNCHECKED
    }
}

private const val UNCHECKED = -1

private fun UploadProgress.fraction(): Float? = when (this) {
    UploadProgress.Requesting -> null
    is UploadProgress.Transferring -> if (total > 0) sent.toFloat() / total else 0f
    UploadProgress.Confirming -> 1f
}

private fun batchNotice(sent: Int, total: Int, unfavoured: Int, failure: Throwable?): TvNotice {
    val pictures = if (sent == 1) "1 picture" else "$sent pictures"
    return when {
        failure != null || sent < total -> {
            val reason = failure?.userMessage() ?: "Connect to the TV first."
            TvNotice("Sent $pictures of $total, then stopped. $reason", NoticeTone.Failed)
        }

        unfavoured == UNCHECKED ->
            TvNotice("Sent $pictures. Could not check that they went into the picked slideshow.", NoticeTone.Unsure)

        unfavoured > 0 ->
            TvNotice("Sent $pictures. $unfavoured did not go into the picked slideshow.", NoticeTone.Unsure)

        else -> TvNotice("Sent $pictures.", NoticeTone.Done)
    }
}
