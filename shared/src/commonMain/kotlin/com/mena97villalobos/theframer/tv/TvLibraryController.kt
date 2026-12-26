package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.SelectOutcome
import com.mena97villalobos.theframer.tv.protocol.delete
import com.mena97villalobos.theframer.tv.protocol.setFavourite
import com.mena97villalobos.theframer.tv.protocol.thumbnails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How many thumbnails one transfer asks for, so the grid fills in steps and no socket runs for long. */
private const val THUMBNAILS_PER_TRANSFER = 12

/**
 * My Photos on the connected TV: listing with thumbnails, showing one, the slideshow mark, and delete.
 * [onShown] is called when another picture may be on the screen.
 */
internal class TvLibraryController(
    private val access: TvSessionAccess,
    private val desk: TvLibraryDesk,
    private val log: TvSendLog,
    private val scope: CoroutineScope,
    private val onShown: () -> Unit = {},
) {
    private val mutableState = desk.state
    private var listing: Job? = null

    /** The pictures and what is being done with them. */
    val state: StateFlow<TvLibraryState> = mutableState.asStateFlow()

    /** Reads My Photos again, then its thumbnails. A list already on screen stays there meanwhile. */
    fun refresh() {
        listing?.cancel()
        listing = scope.launch {
            if (mutableState.value.loaded == null) mutableState.update { it.copy(listing = LibraryListing.Loading) }
            mutableState.update { it.copy(notice = null) }
            val pictures = access.withSession { desk.listPictures(it) }
            mutableState.update { it.withList(pictures) }
            mutableState.value.loaded?.let { now ->
                loadThumbnails(now.pictures.map { it.contentId }.filter { it !in now.thumbnails })
                // Last: a TV that does not know the question says nothing, and the pictures would wait for that.
                access.withSession { desk.readFreeSpace(it) }
            }
        }
    }

    private suspend fun loadThumbnails(ids: List<String>) {
        mutableState.updateLoaded { it.copy(thumbnailsDone = ids.isEmpty()) }
        // A missing thumbnail shows a placeholder. After a failed transfer the next one would only fail too, and
        // whatever the user asks for meanwhile would wait behind it.
        val chunks = ids.chunked(THUMBNAILS_PER_TRANSFER).iterator()
        var going = true
        while (going && chunks.hasNext()) {
            val chunk = chunks.next()
            val arrived = access.withSession { it.session.thumbnails(chunk) }?.getOrNull()
            going = arrived != null
            mutableState.updateLoaded { it.copy(thumbnails = it.thumbnails + arrived.orEmpty()) }
        }
        mutableState.updateLoaded { it.copy(thumbnailsDone = true) }
    }

    /** Forgets everything; the TV was forgotten, or another one took its place. */
    fun reset() {
        listing?.cancel()
        desk.reset()
    }

    /** Adds [contentId] to the selection, or takes it out. */
    fun toggleSelected(contentId: String) = mutableState.update { state ->
        val selected = if (contentId in state.selected) state.selected - contentId else state.selected + contentId
        state.copy(selected = selected, notice = null)
    }

    /** Empties the selection. */
    fun clearSelection() = mutableState.update { it.copy(selected = emptySet()) }

    /** Takes the result line away once it was read. */
    fun clearNotice() = mutableState.update { it.copy(notice = null) }

    /** Shows [contentId] on the TV now. */
    fun show(contentId: String) = desk.act { connection ->
        val outcome = connection.session.show(contentId)
        onShown()
        when (outcome) {
            SelectOutcome.Confirmed -> TvNotice("The TV is showing it", NoticeTone.Done)
            else -> TvNotice("Sent. The TV did not confirm it, so check the screen.", NoticeTone.Unsure)
        }
    }

    /** Puts [ids] in My picks, which are the TV's Favourites, or takes them out; then checks the list. */
    fun setInSlideshow(ids: Set<String>, inSlideshow: Boolean) = desk.act { connection ->
        ids.forEach { connection.session.setFavourite(it, inSlideshow) }
        val now = desk.listPictures(connection)
        val missed = now.count { it.contentId in ids && it.inSlideshow != inSlideshow }
        mutableState.update { it.withPictures(now).copy(selected = it.selected - ids) }
        when {
            missed == 0 && inSlideshow -> TvNotice("Added to My picks", NoticeTone.Done)
            missed == 0 -> TvNotice("Taken out of My picks", NoticeTone.Done)
            missed == ids.size -> TvNotice("The TV did not change it. Try again.", NoticeTone.Failed)
            else -> TvNotice("The TV did not change $missed of the ${ids.size} pictures.", NoticeTone.Failed)
        }
    }

    /** Deletes [ids] from the TV, then lists again to see which went. */
    fun delete(ids: Set<String>) = desk.act { connection ->
        val before = mutableState.value.loaded?.pictures.orEmpty().map { it.contentId }.toSet()
        connection.session.delete(ids.toList())
        onShown()
        val now = desk.listPictures(connection)
        val left = now.map { it.contentId }.toSet()
        log.remove(connection.tv.tvKey, ids - left)
        mutableState.update { it.withPictures(now).copy(selected = it.selected - ids) }
        if (mutableState.value.freeBytes != null) desk.readFreeSpace(connection)
        deleteNotice(ids, before, left)
    }
}

private fun MutableStateFlow<TvLibraryState>.updateLoaded(
    change: (LibraryListing.Loaded) -> LibraryListing.Loaded,
) = update { state -> state.loaded?.let { state.copy(listing = change(it)) } ?: state }

/** This state after the TV answered with [pictures]: null when it was not connected. */
private fun TvLibraryState.withList(pictures: Result<List<TvPicture>>?): TvLibraryState = when {
    pictures == null -> if (loaded == null) copy(listing = LibraryListing.Idle) else this

    pictures.isSuccess -> withPictures(pictures.getOrThrow())

    // A list that is on screen is worth more than the message that a new one did not come.
    loaded != null -> copy(notice = TvNotice(pictures.message(), NoticeTone.Failed))

    else -> copy(listing = LibraryListing.Failed(pictures.message()))
}

private fun Result<*>.message(): String = exceptionOrNull()?.userMessage().orEmpty()

/** What to say after deleting [ids]: [before] was on the TV then and [left] is now. */
private fun deleteNotice(ids: Set<String>, before: Set<String>, left: Set<String>): TvNotice {
    val kept = ids.count { it in left }
    return when {
        kept > 0 -> TvNotice("The TV kept $kept of the ${pictureCount(ids.size)}. Try again.", NoticeTone.Failed)

        // Nothing at all is what a TV says when it cannot read its own list, too.
        left.isEmpty() && (before - ids).isNotEmpty() ->
            TvNotice("The TV lists no pictures at all now. Check on the TV what is left.", NoticeTone.Unsure)

        else -> TvNotice("Deleted ${pictureCount(ids.size)}", NoticeTone.Done)
    }
}

/** "1 picture", "3 pictures". */
internal fun pictureCount(count: Int): String = if (count == 1) "1 picture" else "$count pictures"
