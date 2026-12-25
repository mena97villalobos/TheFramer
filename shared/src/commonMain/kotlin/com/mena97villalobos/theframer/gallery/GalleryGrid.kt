package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.LocalPlatformContext
import coil3.network.ConnectivityChecker
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.input.SearchField
import com.mena97villalobos.designsystem.tokens.DesignSpace
import kotlinx.coroutines.flow.first

private const val LOADING_TILES = 6

/** The next works are added when no more than this many of the last ones are still below the screen. */
private const val LOAD_AHEAD = 6

/**
 * Everything under the gallery's top bar, as one scrolling grid: the search field, what to choose from, and the
 * pictures. [onAsk] runs a change of [search] and shows its answer from the start.
 */
@Composable
internal fun GalleryGrid(
    search: GallerySearch,
    grid: LazyGridState,
    searchFocus: FocusRequester,
    onAsk: (GallerySearch.() -> Unit) -> Unit,
    onOpen: (Artwork) -> Unit,
) {
    val request = search.request
    val feed = remember(request) { galleryFeeds.feed(request) }
    // Keyed, because a state that only changes its source shows the pictures of the last one for another frame.
    val state by key(feed) { feed.state.collectAsState() }
    LaunchedEffect(feed) { galleryFeeds.show(feed) }
    LoadAhead(feed, state, grid)

    var choosing by rememberSaveable { mutableStateOf(false) }
    // Counts the tries to come back online: each makes the tiles anew, so that they ask for their pictures again.
    var attempt by remember { mutableIntStateOf(0) }
    val online = isOnline(state.failed, attempt)
    val phase = state.phase(online)
    val retry = {
        if (!online) attempt++
        feed.retry()
    }

    ArtGrid(state = grid) {
        wide("search") {
            SearchField(
                value = search.field,
                onValueChange = search::type,
                fieldName = "Search the gallery",
                clearLabel = "Clear search",
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                placeholder = "Search artists, titles, places",
                onSearch = { onAsk { submit() } },
            )
        }
        wide("choices") {
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
                KindRow(request.kind, onSelect = { kind -> onAsk { showKind(kind) } })
                ThemeRow(request, onSelect = { theme -> onAsk { toggle(theme) } })
                CollectionRow(
                    source = request.source,
                    onChoose = { choosing = true },
                    onSurprise = if (state.artworks.isEmpty()) null else ({ onOpen(state.artworks.random()) }),
                )
                if (phase == FeedPhase.Loading || phase == FeedPhase.Pictures) {
                    SectionBlurb(
                        text = state.resultsLine(request.kind),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        subdued = true,
                    )
                }
            }
        }
        if (phase == FeedPhase.Pictures && !online) wide("offline") { OfflineBanner(retry) }
        when (phase) {
            FeedPhase.Loading -> items(LOADING_TILES, contentType = { "loading" }) { LoadingTile() }

            FeedPhase.Pictures -> items(state.artworks, key = { it.key }, contentType = { "artwork" }) { artwork ->
                key(attempt) { ArtworkTile(artwork, onOpen) }
            }

            else -> wide("message") { GalleryMessage(phase, request, state.failed.values.firstOrNull(), onAsk, retry) }
        }
        lastRows(state, request.kind, phase, online, retry)
    }
    if (choosing) {
        CollectionSheet(
            kind = request.kind,
            current = request.source,
            onSelect = { source ->
                choosing = false
                onAsk { showCollection(source) }
            },
            onDismiss = { choosing = false },
        )
    }
}

/** What is still coming, and what did not come, under the pictures. */
private fun LazyGridScope.lastRows(
    state: FeedState,
    kind: GalleryKind,
    phase: FeedPhase,
    online: Boolean,
    onRetry: () -> Unit,
) {
    val coming = when {
        phase != FeedPhase.Pictures -> null
        state.asking.isNotEmpty() -> "Asking more ${kind.keeper}s"
        state.loadingMore -> "Getting more pictures"
        else -> null
    }
    if (coming != null) wide("coming") { ComingRow(coming) }
    val notice = state.notice(kind)
    val alreadySaid = !online || phase == FeedPhase.NoAnswer
    if (notice != null && !alreadySaid) wide("missing") { MissingBanner(notice, onRetry) }
}

/** An item over the whole width of the grid. */
private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }

/** Asks [feed] for more whenever the end of the list comes near, and forgets a place in a list that is gone. */
@Composable
private fun LoadAhead(feed: GalleryFeed, state: FeedState, grid: LazyGridState) {
    val count = state.artworks.size
    LaunchedEffect(Unit) {
        // After a restart of the process the scroll position is restored, and the list it belongs to is not.
        if (count == 0) grid.scrollToItem(0)
    }
    LaunchedEffect(feed, count, state.hasMore) {
        if (!state.hasMore) return@LaunchedEffect
        // Compared with the count and not with the grid's own total, which can still be the one before the last answer.
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.first { it >= count - LOAD_AHEAD }
        feed.more()
    }
}

/** Whether the phone has a connection, looked up when an answer fails and at each [attempt] to come back online. */
@OptIn(ExperimentalCoilApi::class)
@Composable
private fun isOnline(failed: Map<ArtSource, GalleryError>, attempt: Int): Boolean {
    val context = LocalPlatformContext.current
    val checker = remember(context) { ConnectivityChecker(context) }
    return remember(checker, failed, attempt) { checker.isOnline() }
}
