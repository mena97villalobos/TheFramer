package com.mena97villalobos.theframer.tv.protocol

/** Everything the TV lists, in every folder. A favourite appears twice: in its own folder and in Favourites. */
internal suspend fun ArtSession.contentList(): List<TvArtItem> = readContentList().also(known::addAll)

/** [contentList] without marking what it lists as known: for telling an upload's picture from the earlier ones. */
internal suspend fun ArtSession.readContentList(): List<TvArtItem> = parseContentList(contentListReply())

private suspend fun ArtSession.contentListReply(): ArtReply =
    request("get_content_list", timeoutMillis = timeouts.listMillis)
        ?: throw FrameTvException.NoReply("get_content_list")

/**
 * Whether the TV lists [contentId], or null when its list does not tell. An empty list says that it is gone. A blank
 * one, which art API 6.0 is reported to send at times, says nothing.
 */
internal suspend fun ArtSession.lists(contentId: String): Boolean? {
    val reply = contentListReply()
    val blank = reply.string("content_list")?.isBlank() == true
    return if (blank) null else parseContentList(reply).also(known::addAll).any { it.contentId == contentId }
}

/** The new picture among what the TV lists after an upload it did not confirm; null when the list does not tell. */
internal suspend fun ArtSession.findUnconfirmed(imageDate: String): String? = try {
    known.findUpload(readContentList(), imageDate)
} catch (_: FrameTvException.Protocol) {
    null
} catch (_: FrameTvException.TvError) {
    null
}

/** The picture an earlier upload sent with [imageDate], when the TV has exactly one with that date. */
internal suspend fun ArtSession.findSentAt(imageDate: String): String? = contentList()
    .filter { it.categoryId == ArtCategory.MY_PHOTOS && it.imageDate == imageDate }
    .distinctBy { it.contentId }
    .singleOrNull()
    ?.contentId
