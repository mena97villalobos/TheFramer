package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.TvMat
import com.mena97villalobos.theframer.tv.protocol.TvMatColour
import com.mena97villalobos.theframer.tv.protocol.TvMats
import com.mena97villalobos.theframer.tv.protocol.contentList
import com.mena97villalobos.theframer.tv.protocol.filterPreviews
import com.mena97villalobos.theframer.tv.protocol.filters
import com.mena97villalobos.theframer.tv.protocol.mats
import com.mena97villalobos.theframer.tv.protocol.parseMat
import com.mena97villalobos.theframer.tv.protocol.setFilter
import com.mena97villalobos.theframer.tv.protocol.setMat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the TV can do to a picture that is on it. */
internal data class TvMatState(
    /** The TV's mats; null while they are not known, and for a TV without any. */
    val mats: TvMats? = null,
    /** The TV's photo filters, by the names it wants back. */
    val filters: List<String> = emptyList(),
    /** A small picture of what each filter does, for those that arrived. */
    val previews: Map<String, ByteArray> = emptyMap(),
    /** Whether no more previews will come. */
    val previewsDone: Boolean = false,
)

/**
 * The mats and photo filters the TV has, and putting them on a picture. [onColours] hears the colours of the mats, as
 * this TV gives them.
 */
internal class TvMatController(
    private val access: TvSessionAccess,
    private val desk: TvLibraryDesk,
    private val scope: CoroutineScope,
    private val onColours: (List<TvMatColour>) -> Unit,
) {
    private val mutableState = MutableStateFlow(TvMatState())
    private var asking: Job? = null
    private var showing: Job? = null

    /** The mats and filters as far as they are known. */
    val state: StateFlow<TvMatState> = mutableState.asStateFlow()

    /**
     * Asks the TV what it has, unless it said so before. The pictures come first: a TV that does not know these
     * questions says nothing, and they would wait for that.
     */
    fun load() {
        if (asking?.isActive == true) return
        asking = scope.launch {
            desk.state.first { it.listing is LibraryListing.Failed || it.loaded?.thumbnailsDone == true }
            if (mutableState.value.mats == null) {
                access.withSession { it.session.mats() }?.getOrNull()?.let { mats ->
                    mutableState.update { it.copy(mats = mats) }
                    onColours(mats.colours)
                }
            }
            if (mutableState.value.filters.isEmpty()) {
                access.withSession { it.session.filters() }?.getOrNull()?.let { filters ->
                    mutableState.update { it.copy(filters = filters) }
                }
            }
        }
    }

    /** Fetches the pictures of what the filters do, once. */
    fun loadPreviews() {
        val state = mutableState.value
        if (state.filters.isEmpty() || state.previewsDone || showing?.isActive == true) return
        showing = scope.launch {
            val previews = access.withSession { it.session.filterPreviews(state.filters) }?.getOrNull().orEmpty()
            mutableState.update { it.copy(previews = previews, previewsDone = true) }
        }
    }

    /** Puts the TV's own [mat] around [contentId], or takes away the one it has; then checks the list. */
    fun setMat(contentId: String, mat: TvMat?) = desk.act { connection ->
        connection.session.setMat(contentId, mat)
        val items = connection.session.contentList()
        desk.state.update { it.withPictures(desk.toPictures(connection, items)) }
        val now = items.firstOrNull { it.contentId == contentId }?.matteId
        when {
            now == null -> TvNotice("Sent. The TV did not confirm the mat, so check the screen.", NoticeTone.Unsure)
            parseMat(now) != mat -> TvNotice("The TV did not change the mat. Try another one.", NoticeTone.Failed)
            mat == null -> TvNotice("The TV took the mat away", NoticeTone.Done)
            else -> TvNotice("The TV put the mat around it", NoticeTone.Done)
        }
    }

    /** Puts one of the TV's photo filters on [contentId]. The TV may do so without a word, and does not tell later. */
    fun setFilter(contentId: String, filter: String) = desk.act { connection ->
        val answered = connection.session.setFilter(contentId, filter)
        desk.state.update { it.copy(filters = it.filters + (contentId to filter)) }
        if (answered) {
            TvNotice("The TV changed the effect", NoticeTone.Done)
        } else {
            TvNotice("Sent. The TV did not confirm the effect, so check the screen.", NoticeTone.Unsure)
        }
    }

    /** Forgets everything; the TV was forgotten, or another one took its place. */
    fun reset() {
        asking?.cancel()
        showing?.cancel()
        mutableState.value = TvMatState()
    }
}
