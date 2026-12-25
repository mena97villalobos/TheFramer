package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.Stable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** How many works a source shows when it first answers: few, so that the first screen shows more than one source. */
internal const val FIRST_HANDFUL = 3

/** How many it shows each time after that, before the others have their turn. */
internal const val NEXT_HANDFUL = 6

/** How long a source may take to answer before it counts as not answering, unless it says otherwise. */
internal const val SOURCE_LIMIT_MS = 20_000L

/**
 * How long the sources that answered hold back their second handful, and those that need many requests their first
 * one, for the quick sources still being asked. After that a source that hangs holds up nobody.
 */
internal const val PATIENCE_MS = 4_000L

private const val QUICK_AT_ONCE = 4
private const val HEAVY_AT_ONCE = 2

/**
 * What a gallery list shows: the works of [kind] that match [query], or the featured ones when it is blank. A null
 * [source] stands for every collection of that kind.
 */
internal data class FeedRequest(val kind: GalleryKind, val source: ArtSource? = null, val query: String = "")

/** A gallery list as far as it has come. */
internal data class FeedState(
    /** In the order they arrived: new works only ever join at the end. */
    val artworks: List<Artwork> = emptyList(),
    /** The sources that have not answered at all yet. */
    val asking: Set<ArtSource> = emptySet(),
    /** Whether a further page is on its way from a source that answered before. */
    val loadingMore: Boolean = false,
    /** The sources whose last answer did not come, and why. */
    val failed: Map<ArtSource, GalleryError> = emptyMap(),
    /** Whether that is every source, and none ever answered. */
    val allFailed: Boolean = false,
    /** How many single works their sources could not deliver. */
    val missing: Int = 0,
    /** Whether [GalleryFeed.more] has something to add now. */
    val hasMore: Boolean = false,
    /** Whether everything there is has come, except from the sources that failed. */
    val isComplete: Boolean = false,
)

/**
 * The growing list behind the gallery. It asks every one of the collections and adds works at the end as the answers
 * come, first a few from each and then more of each in turn, so nothing already on the screen ever moves.
 *
 * Sources that answer a page with one request go first, [QUICK_AT_ONCE] at a time; the others follow,
 * [HEAVY_AT_ONCE] at a time. One that fails, or takes longer than its limit, leaves the rest alone.
 *
 * [scope] must run one coroutine at a time: that is what guards the state in here. The functions return at once, and
 * their effect shows in [state].
 */
@Stable
internal class GalleryFeed(
    val request: FeedRequest,
    collections: List<ArtCollection>,
    private val scope: CoroutineScope,
) {
    private val lanes = collections.map(::Lane)
    private val firstHandful = if (lanes.size > 1) FIRST_HANDFUL else Int.MAX_VALUE
    private val nextHandful = if (lanes.size > 1) NEXT_HANDFUL else Int.MAX_VALUE
    private val quickTurns = Semaphore(QUICK_AT_ONCE)
    private val heavyTurns = Semaphore(HEAVY_AT_ONCE)
    private val known = mutableSetOf<String>()
    private var shown = emptyList<Artwork>()
    private var started = false
    private var patience: Job? = null
    private val mutableState = MutableStateFlow(FeedState(asking = lanes.map { it.source }.toSet()))

    /** The list now. One that was not started yet says it is asking, so a screen opens on its loading state. */
    val state: StateFlow<FeedState> = mutableState.asStateFlow()

    /** Asks the sources that have not answered yet and, when there is nothing to show, those that failed too. */
    fun start() = act {
        started = true
        val open = lanes.filter { it.asking == null && it.nextPage == 0 && (it.error == null || shown.isEmpty()) }
        open.forEach { ask(it, listOf(it.nextPage)) }
        if (open.size > 1) {
            patience = scope.launch {
                delay(PATIENCE_MS)
                patience = null
                publish()
            }
        }
    }

    /** Adds the next handful of every source, and asks the ones that ran out for their next page. */
    fun more() = act {
        lanes.filter { it.asking == null && it.error == null }.forEach { lane ->
            shown = shown + lane.next(nextHandful)
            if (lane.isOut) ask(lane, listOf(lane.nextPage))
        }
    }

    /** Asks again, but only the sources that did not answer or that could not deliver some of their works. */
    fun retry() = act {
        lanes.filter { it.asking == null }.forEach { lane ->
            val pages = lane.gaps.keys + listOfNotNull(lane.nextPage.takeIf { lane.error != null })
            if (pages.isNotEmpty()) ask(lane, pages.toList())
        }
    }

    /** Drops what is still being asked; [start] picks it up again. [state] stays as it was for that moment. */
    fun stop() = act {
        started = false
        patience?.cancel()
        patience = null
        lanes.forEach { lane ->
            lane.asking?.cancel()
            lane.asking = null
        }
    }

    private fun act(change: () -> Unit) {
        scope.launch {
            change()
            publish()
        }
    }

    private fun ask(lane: Lane, pages: List<Int>) {
        lane.error = null
        lane.asking = scope.launch {
            if (!lane.quick) letQuickOnesGoFirst()
            val turns = if (lane.quick) quickTurns else heavyTurns
            turns.withPermit { pages.forEach { page -> receive(lane, page, answer(lane, page)) } }
            lane.asking = null
            publish()
        }
    }

    private suspend fun letQuickOnesGoFirst() {
        withTimeoutOrNull(PATIENCE_MS) { lanes.filter { it.quick }.mapNotNull { it.asking }.joinAll() }
    }

    private suspend fun answer(lane: Lane, page: Int): GalleryResult<ArtPage> {
        val answer = try {
            withTimeout(lane.collection.limitMillis) { lane.collection.page(request.query, page) }
        } catch (_: TimeoutCancellationException) {
            GalleryResult.Failure(GalleryError.Timeout)
        }
        // An answer that was already on its way when the feed was stopped is asked for again by start().
        currentCoroutineContext().ensureActive()
        return answer
    }

    private fun receive(lane: Lane, page: Int, answer: GalleryResult<ArtPage>) {
        val error = answer.problem(firstOf = request.takeIf { page == 0 })
        if (answer is GalleryResult.Success && error == null) {
            val handful = if (lane.nextPage == 0) firstHandful else nextHandful
            lane.take(page, answer.value, fresh = answer.value.artworks.filter { known.add(it.key) })
            shown = shown + lane.next(handful)
        } else if (page == lane.nextPage) {
            // Any other page was asked again for its missing works, and those are still missing.
            lane.error = error
        }
    }

    private fun publish() {
        if (!started) return
        val (asked, free) = lanes.partition { it.asking != null }
        val first = asked.filter { it.nextPage == 0 }
        val holdBack = patience != null && first.any { it.quick }
        mutableState.value = FeedState(
            artworks = shown,
            asking = first.map { it.source }.toSet(),
            loadingMore = asked.size > first.size,
            failed = lanes.mapNotNull { lane -> lane.error?.let { lane.source to it } }.toMap(),
            allFailed = lanes.isNotEmpty() && lanes.all { it.error != null && it.nextPage == 0 },
            missing = free.sumOf { it.gaps.values.sum() },
            hasMore = !holdBack && free.any { it.error == null && !it.isDone },
            isComplete = asked.isEmpty() && free.all { it.error != null || it.isDone },
        )
    }
}

/**
 * Why this is no answer at all, or null when it is one. A first page ([firstOf] its request) with nothing on it is
 * only an answer to a search: every source has featured works, and works that did not load are not "nothing found".
 */
private fun GalleryResult<ArtPage>.problem(firstOf: FeedRequest?): GalleryError? = when (this) {
    is GalleryResult.Failure -> error

    is GalleryResult.Success -> when {
        firstOf == null || value.artworks.isNotEmpty() -> null
        value.failed > 0 -> GalleryError.Timeout
        firstOf.query.isBlank() -> GalleryError.Malformed
        else -> null
    }
}

/** What one source has sent so far, and what is left to ask it. */
private class Lane(val collection: ArtCollection) {
    val source: ArtSource = collection.source
    val quick: Boolean = collection.quick

    /** Works that came but are not shown yet. */
    val waiting = ArrayDeque<Artwork>()
    var nextPage = 0
    var hasNextPage = true

    /** Why [nextPage] did not come. */
    var error: GalleryError? = null

    /** The pages that came with works missing, and how many. */
    val gaps = mutableMapOf<Int, Int>()

    /** The request that is on its way or waits for its turn. */
    var asking: Job? = null

    /** Whether nothing is waiting and there is another page to ask for. */
    val isOut: Boolean get() = waiting.isEmpty() && hasNextPage

    /** Whether all it has was shown. */
    val isDone: Boolean get() = waiting.isEmpty() && !hasNextPage

    fun take(page: Int, found: ArtPage, fresh: List<Artwork>) {
        waiting += fresh
        gaps.remove(page)
        if (found.failed > 0) gaps[page] = found.failed
        if (page == nextPage) {
            nextPage++
            // A page with nothing new ends the source, or one that repeats itself would be asked for ever.
            hasNextPage = found.hasMore && fresh.isNotEmpty()
        }
    }

    /** Takes the next [count] works, or the few that are left. */
    fun next(count: Int): List<Artwork> = List(minOf(count, waiting.size)) { waiting.removeFirst() }
}
