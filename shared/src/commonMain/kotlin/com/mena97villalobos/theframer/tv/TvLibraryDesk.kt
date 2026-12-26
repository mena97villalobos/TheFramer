package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtCategory
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.TvArtItem
import com.mena97villalobos.theframer.tv.protocol.contentList
import com.mena97villalobos.theframer.tv.protocol.freeBytes
import com.mena97villalobos.theframer.tv.protocol.parseMat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The pictures on the TV and the one thing at a time that is done with them, for the controllers that do it. */
internal class TvLibraryDesk(
    private val access: TvSessionAccess,
    private val log: TvSendLog,
    private val scope: CoroutineScope,
    private val dayLabel: (year: Int, month: Int, day: Int) -> String?,
) {
    /** The pictures and what is being done with them. */
    val state = MutableStateFlow(TvLibraryState())
    private var acting: Job? = null

    /** Does [work] and shows what came of it; nothing while something else is being done. */
    fun act(work: suspend (TvConnection) -> TvNotice) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, notice = null) }
        acting = scope.launch {
            val result = access.withSession(work = work)
            val error = result?.exceptionOrNull()
            // A dropped connection has its own banner; a second one here would outlive it.
            val dropped = result == null || error is FrameTvException.ConnectionLost
            val notice = result?.getOrNull() ?: error?.let { TvNotice(it.userMessage(), NoticeTone.Failed) }
            state.update { it.copy(busy = false, notice = notice.takeUnless { dropped }) }
        }
    }

    /** Reads My Photos over [connection]. */
    suspend fun listPictures(connection: TvConnection): List<TvPicture> =
        toPictures(connection, connection.session.contentList())

    /** The pictures among [items], as the app shows them. */
    suspend fun toPictures(connection: TvConnection, items: List<TvArtItem>): List<TvPicture> =
        myPhotos(items, log.sentTo(connection.tv.tvKey), dayLabel)

    /** Asks how much room is left, over the [connection] of the work under way: to wait for another would never end. */
    suspend fun readFreeSpace(connection: TvConnection) {
        val free = connection.session.freeBytes(connection.apiVersion)
        state.update { it.copy(freeBytes = free) }
    }

    /** Forgets everything. */
    fun reset() {
        acting?.cancel()
        state.value = TvLibraryState()
    }
}

/**
 * This state with [pictures] listed, keeping the thumbnails and the selection of those still there. A picture the TV
 * had no thumbnail for before has none now: nobody asks again after a change, and its tile must not wait for one.
 */
internal fun TvLibraryState.withPictures(pictures: List<TvPicture>): TvLibraryState {
    val ids = pictures.map { it.contentId }.toSet()
    val kept = loaded?.thumbnails.orEmpty().filterKeys { it in ids }
    val asked = loaded?.takeIf { it.thumbnailsDone }?.pictures.orEmpty().map { it.contentId }
    return copy(
        listing = LibraryListing.Loaded(pictures, kept, thumbnailsDone = (ids - kept.keys).all { it in asked }),
        selected = selected intersect ids,
    )
}

/**
 * My Photos, newest first, each marked when it is also in Favourites, with the names of the ones this app [sent].
 * [dayLabel] writes the day of the others.
 */
internal fun myPhotos(
    items: List<TvArtItem>,
    sent: Map<String, SentPicture>,
    dayLabel: (year: Int, month: Int, day: Int) -> String?,
): List<TvPicture> {
    val favourites = items.filter { it.categoryId == ArtCategory.FAVOURITES }.map { it.contentId }.toSet()
    return items.filter { it.categoryId == ArtCategory.MY_PHOTOS }
        .distinctBy { it.contentId }
        .sortedWith(compareByDescending<TvArtItem> { it.imageDate.orEmpty() }.thenByDescending { it.contentId })
        .map {
            val picture = sent[it.contentId]
            TvPicture(
                contentId = it.contentId,
                inSlideshow = it.contentId in favourites,
                sentOn = sentDay(it.imageDate, dayLabel),
                title = picture?.title,
                artist = picture?.artist,
                export = picture?.path,
                mat = parseMat(it.matteId),
            )
        }
}
