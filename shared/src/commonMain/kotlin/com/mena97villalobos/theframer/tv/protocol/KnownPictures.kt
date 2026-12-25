package com.mena97villalobos.theframer.tv.protocol

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The content ids that cannot belong to the next upload: the TV listed them, announced them earlier, or gave them to
 * an upload before. A TV may confirm an upload late and without the request's id, so an id is only believed when it is
 * not here.
 */
internal class KnownPictures {
    private data class Known(val ids: Set<String> = emptySet(), val listed: Boolean = false)

    private val known = MutableStateFlow(Known())

    operator fun contains(contentId: String): Boolean = contentId in known.value.ids

    fun add(contentId: String) = known.update { it.copy(ids = it.ids + contentId) }

    /** Takes in a whole [list]: from now on, one id more in My Photos is a new picture. */
    fun addAll(list: List<TvArtItem>) = known.update { before ->
        Known(ids = before.ids + list.map { it.contentId }, listed = true)
    }

    /**
     * The upload sent with [imageDate] among what the TV lists now, or null when that is not certain. The TV keeps the
     * date it was given; for one that rewrites it, a single new picture since the last list is the upload too.
     */
    fun findUpload(list: List<TvArtItem>, imageDate: String): String? {
        val before = known.value
        val fresh = list.filter { it.categoryId == ArtCategory.MY_PHOTOS && it.contentId !in before.ids }
            .distinctBy { it.contentId }
        val dated = fresh.filter { it.imageDate == imageDate }
        return (dated.singleOrNull() ?: fresh.singleOrNull().takeIf { before.listed })?.contentId
    }
}
