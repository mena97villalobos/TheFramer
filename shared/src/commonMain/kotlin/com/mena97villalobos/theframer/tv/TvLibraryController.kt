package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtCategory
import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.SelectOutcome
import com.mena97villalobos.theframer.tv.protocol.TvArtItem
import com.mena97villalobos.theframer.tv.protocol.contentList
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

private const val NOT_CONNECTED = "Connect to the TV first."

/** My Photos on the connected TV: listing with thumbnails, showing one, the slideshow mark, and delete. */
internal class TvLibraryController(private val access: TvSessionAccess, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(TvLibraryState())
    private var listing: Job? = null

    /** The section state. */
    val state: StateFlow<TvLibraryState> = mutableState.asStateFlow()

    /** Reads My Photos again, then its thumbnails. */
    fun refresh() {
        listing?.cancel()
        listing = scope.launch {
            // A list already on screen stays there while the new one loads, with the thumbnails it has.
            val shown = mutableState.value.listing as? LibraryListing.Loaded
            if (shown == null) mutableState.update { it.copy(listing = LibraryListing.Loading) }
            val pictures = access.withSession { session, _ -> myPhotos(session.contentList()) }
            if (pictures == null) {
                mutableState.update { it.copy(listing = LibraryListing.Idle) }
                return@launch
            }
            val loaded = pictures.fold(
                onSuccess = { list ->
                    val ids = list.map { it.contentId }.toSet()
                    val kept = shown?.thumbnails.orEmpty().filterKeys { it in ids }
                    LibraryListing.Loaded(list, kept, thumbnailsDone = kept.keys == ids)
                },
                onFailure = { LibraryListing.Failed(it.userMessage()) },
            )
            mutableState.update { state ->
                val ids = (loaded as? LibraryListing.Loaded)?.pictures?.map { it.contentId }.orEmpty().toSet()
                state.copy(listing = loaded, selected = state.selected intersect ids)
            }
            if (loaded is LibraryListing.Loaded) {
                loadThumbnails(loaded.pictures.map { it.contentId }.filter { it !in loaded.thumbnails })
            }
        }
    }

    private suspend fun loadThumbnails(ids: List<String>) {
        for (chunk in ids.chunked(THUMBNAILS_PER_TRANSFER)) {
            // A missing thumbnail shows a placeholder; a failed transfer is not worth a message over the grid.
            val arrived = access.withSession { session, _ -> session.thumbnails(chunk) }?.getOrNull().orEmpty()
            mutableState.update { state ->
                val loaded = state.listing as? LibraryListing.Loaded ?: return@update state
                state.copy(listing = loaded.copy(thumbnails = loaded.thumbnails + arrived))
            }
        }
        mutableState.update { state ->
            val loaded = state.listing as? LibraryListing.Loaded ?: return@update state
            state.copy(listing = loaded.copy(thumbnailsDone = true))
        }
    }

    /** Forgets everything; the TV went away. */
    fun reset() {
        listing?.cancel()
        mutableState.value = TvLibraryState()
    }

    /** Adds [contentId] to the selection, or takes it out. */
    fun toggleSelected(contentId: String) {
        mutableState.update { state ->
            val selected = if (contentId in state.selected) state.selected - contentId else state.selected + contentId
            state.copy(selected = selected, notice = null)
        }
    }

    /** Empties the selection. */
    fun clearSelection() {
        mutableState.update { it.copy(selected = emptySet()) }
    }

    /** Shows [contentId] on the TV now. */
    fun show(contentId: String) = act { session, _ ->
        when (session.select(contentId)) {
            SelectOutcome.Confirmed -> TvNotice("The TV is showing it.", NoticeTone.Done)
            else -> TvNotice("Sent to the TV. It did not confirm, so check the screen.", NoticeTone.Unsure)
        }
    }

    /** Puts [contentId] in the TV's Favourites (the "picked" slideshow), or takes it out, then checks the list. */
    fun setInSlideshow(contentId: String, inSlideshow: Boolean) = act { session, _ ->
        session.setFavourite(contentId, inSlideshow)
        val now = myPhotos(session.contentList())
        updatePictures(now)
        val applied = now.firstOrNull { it.contentId == contentId }?.inSlideshow == inSlideshow
        when {
            !applied -> TvNotice("The TV did not change it. Try again.", NoticeTone.Failed)
            inSlideshow -> TvNotice("Added to your picked slideshow.", NoticeTone.Done)
            else -> TvNotice("Taken out of your picked slideshow.", NoticeTone.Done)
        }
    }

    /** Deletes [ids] from the TV, then lists again to see which went. */
    fun delete(ids: List<String>) {
        if (ids.isEmpty()) return
        act { session, _ ->
            session.delete(ids)
            val now = myPhotos(session.contentList())
            updatePictures(now)
            val kept = ids.count { id -> now.any { it.contentId == id } }
            mutableState.update { it.copy(selected = it.selected - ids.toSet()) }
            if (kept == 0) {
                TvNotice(deletedText(ids.size), NoticeTone.Done)
            } else {
                TvNotice("The TV kept $kept of the ${ids.size} pictures. Try again.", NoticeTone.Failed)
            }
        }
    }

    private fun updatePictures(pictures: List<TvPicture>) {
        mutableState.update { state ->
            val loaded = state.listing as? LibraryListing.Loaded ?: return@update state
            val ids = pictures.map { it.contentId }.toSet()
            state.copy(
                listing = loaded.copy(pictures = pictures, thumbnails = loaded.thumbnails.filterKeys { it in ids }),
            )
        }
    }

    private fun act(block: suspend (ArtSession, String?) -> TvNotice) {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true, notice = null) }
        scope.launch {
            val result = access.withSession(block)
            val notice = when {
                result == null -> TvNotice(NOT_CONNECTED, NoticeTone.Failed)
                result.isSuccess -> result.getOrThrow()
                else -> TvNotice(result.exceptionOrNull()?.userMessage().orEmpty(), NoticeTone.Failed)
            }
            mutableState.update { it.copy(busy = false, notice = notice) }
        }
    }
}

/** My Photos, newest first, each marked when it is also in Favourites. */
internal fun myPhotos(items: List<TvArtItem>): List<TvPicture> {
    val favourites = items.filter { it.categoryId == ArtCategory.FAVOURITES }.map { it.contentId }.toSet()
    return items.filter { it.categoryId == ArtCategory.MY_PHOTOS }
        .distinctBy { it.contentId }
        .sortedWith(compareByDescending<TvArtItem> { it.imageDate.orEmpty() }.thenByDescending { it.contentId })
        .map { TvPicture(it.contentId, inSlideshow = it.contentId in favourites, imageDate = it.imageDate) }
}

private fun deletedText(count: Int): String = if (count == 1) "Deleted 1 picture." else "Deleted $count pictures."
