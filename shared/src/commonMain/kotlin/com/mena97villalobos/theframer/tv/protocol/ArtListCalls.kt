package com.mena97villalobos.theframer.tv.protocol

/** Everything the TV lists, in every folder. A favourite appears twice: in its own folder and in Favourites. */
internal suspend fun ArtSession.contentList(): List<TvArtItem> = readContentList().also(known::addAll)

/** [contentList] without marking what it lists as known: for telling an upload's picture from the earlier ones. */
internal suspend fun ArtSession.readContentList(): List<TvArtItem> {
    val reply = request("get_content_list", timeoutMillis = timeouts.listMillis)
        ?: throw FrameTvException.NoReply("get_content_list")
    return parseContentList(reply)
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
