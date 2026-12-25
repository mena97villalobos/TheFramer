package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** How many lists are kept: enough to go back and forth between the kinds and a few searches. */
internal const val KEPT_FEEDS = 12

/**
 * The gallery's last lists, so that coming back to one, from an artwork or from another search, shows it as it was
 * and asks nobody again. Only the one on the screen goes on asking.
 *
 * The one instance lives as long as the process, like the collections in [collectionFor]. Saved instance state would
 * not do: a few hundred artworks are too large for it, and requests on their way cannot be saved, while they must go
 * on under an open artwork. What the screen itself saves is the request and the scroll position.
 */
internal class GalleryFeeds(
    private val scope: CoroutineScope,
    private val collections: (FeedRequest) -> List<ArtCollection>,
) {
    private val kept = LinkedHashMap<FeedRequest, GalleryFeed>()
    private var current: GalleryFeed? = null

    /** The list for [request]: the one from before when it is still kept, otherwise a new one. */
    fun feed(request: FeedRequest): GalleryFeed =
        kept.getOrPut(request) { GalleryFeed(request, collections(request), scope) }

    /** Goes on with [feed], which is on the screen now, and stops the one that was. */
    fun show(feed: GalleryFeed) {
        if (current !== feed) current?.stop()
        current = feed
        kept.remove(feed.request)
        kept[feed.request] = feed
        while (kept.size > KEPT_FEEDS) kept.remove(kept.keys.first())
        feed.start()
    }
}

/** The app's lists. They are read and changed off the main thread, one step at a time. */
internal val galleryFeeds: GalleryFeeds by lazy {
    GalleryFeeds(CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))) { request ->
        availableSources()
            .filter { if (request.source == null) it.kind == request.kind else it == request.source }
            .map(::collectionFor)
    }
}
