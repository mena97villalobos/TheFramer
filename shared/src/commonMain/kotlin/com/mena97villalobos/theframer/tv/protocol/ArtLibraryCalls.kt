package com.mena97villalobos.theframer.tv.protocol

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonPrimitive

/** Everything the TV lists, in every folder. A favourite appears twice: in its own folder and in Favourites. */
internal suspend fun ArtSession.contentList(): List<TvArtItem> {
    val reply = request("get_content_list", timeoutMillis = timeouts.listMillis)
        ?: throw FrameTvException.NoReply("get_content_list")
    return parseContentList(reply)
}

/**
 * The thumbnails of [contentIds], keyed by content id. Pictures the TV has no thumbnail for are left out, so the map
 * can be smaller than the list.
 */
internal suspend fun ArtSession.thumbnails(contentIds: List<String>): Map<String, ByteArray> {
    if (contentIds.isEmpty()) return emptyMap()
    val fields = mapOf(
        "content_id_list" to contentIdList(contentIds),
        "conn_info" to socketConnInfo(newConnectionId(), newId()),
    )
    val reply = request("get_thumbnail_list", fields, timeouts.listMillis)
        ?: throw FrameTvException.NoReply("get_thumbnail_list")
    val connection = parseConnInfo(reply) ?: throw FrameTvException.Protocol("get_thumbnail_list has no conn_info")
    // The reference library waits a second before a TLS transfer socket, as this app does before an upload.
    if (connection.secured) delay(timeouts.preSocketDelayMillis)
    return receiver.receive(connection, contentIds.size)
}

/** Deletes [contentIds]. Some TVs send no reply, so silence is not a failure: list again to see what is left. */
internal suspend fun ArtSession.delete(contentIds: List<String>) {
    if (contentIds.isEmpty()) return
    request("delete_image_list", mapOf("content_id_list" to contentIdList(contentIds)), timeouts.listMillis)
}

/** Adds [contentId] to Favourites, or takes it out. Listing again shows whether the TV did it. */
internal suspend fun ArtSession.setFavourite(contentId: String, favourite: Boolean) {
    request(
        "change_favorite",
        mapOf("content_id" to JsonPrimitive(contentId), "status" to JsonPrimitive(if (favourite) "on" else "off")),
    )
}

/** The slideshow as the TV reports it, or null when it answers neither name. */
internal suspend fun ArtSession.slideshowStatus(apiVersion: String?): SlideshowStatus? =
    slideshowRequest(apiVersion, "get", emptyMap())?.let(::parseSlideshowStatus)

/**
 * Sets the slideshow: every [minutes] (null turns it off) through the pictures in [categoryId]. Returns whether the
 * TV answered; it may apply the setting without a word.
 */
internal suspend fun ArtSession.setSlideshow(
    apiVersion: String?,
    minutes: Int?,
    categoryId: String,
    shuffle: Boolean,
): Boolean = slideshowRequest(apiVersion, "set", slideshowFields(minutes, categoryId, shuffle)) != null

/**
 * The intervals, in minutes, the TV offers. Only art API 6 has the request, and older TVs from 2022 on ignore a
 * request they do not know, so it is not sent to them: they get an empty list at once.
 */
internal suspend fun ArtSession.slideshowIntervals(apiVersion: String?): List<Int> = try {
    if (listsSlideshowIntervals(apiVersion)) {
        request("get_available_slideshow_intervals")?.let(::parseSlideshowIntervals).orEmpty()
    } else {
        emptyList()
    }
} catch (_: FrameTvException.TvError) {
    emptyList()
}

/** Sends `<action>_<name>_status` with the name [apiVersion] should know first, then the other one. */
private suspend fun ArtSession.slideshowRequest(
    apiVersion: String?,
    action: String,
    fields: Map<String, kotlinx.serialization.json.JsonElement>,
): ArtReply? {
    var refused: FrameTvException.TvError? = null
    for (name in slideshowNames(apiVersion)) {
        val reply = try {
            request("${action}_${name}_status", fields)
        } catch (e: FrameTvException.TvError) {
            refused = e
            null
        }
        if (reply != null) return reply
    }
    refused?.let { throw it }
    return null
}

private const val FIRST_INTERVALS_API_MAJOR = 6

/** Whether [apiVersion] has `get_available_slideshow_intervals` (art API 6 and later). */
private fun listsSlideshowIntervals(apiVersion: String?): Boolean {
    val major = apiVersion?.substringBefore('.')?.trim()?.toIntOrNull()
    return major != null && major >= FIRST_INTERVALS_API_MAJOR
}
