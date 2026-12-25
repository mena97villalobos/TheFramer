package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.mena97villalobos.designsystem.component.ScreenScaffold

/** Finds free-to-use art by looking or by name; [onOpen] opens the chosen work. [start] says what it opens on. */
@Composable
fun GalleryScreen(
    start: GalleryStart,
    onOpen: (Artwork) -> Unit,
    onOpenSavedList: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val search = rememberSaveable(saver = GallerySearch.Saver) { GallerySearch(start, availableSources()) }
    var searchesInBar by rememberSaveable { mutableStateOf(false) }
    val isLow = lowWindow
    val grid = rememberLazyGridState()
    StayAtTheTop(grid, isLow)
    // The list of a low window has no search field that could be in view.
    val fieldIsGone by remember(grid, isLow) { derivedStateOf { isLow || grid.firstVisibleItemIndex > 0 } }
    val focus = LocalFocusManager.current
    val ask: (GallerySearch.() -> Unit) -> Unit = { change ->
        val before = search.request
        focus.clearFocus()
        searchesInBar = false
        search.change()
        // A new list shows from its start, whatever was on the screen before.
        if (search.request != before) grid.requestScrollToItem(0)
    }
    ScreenScaffold(
        modifier = modifier,
        keyboardAware = true,
        topBar = {
            if (searchesInBar) {
                GallerySearchBar(
                    onSearch = { text -> ask { searchFor(text) } },
                    onClose = { searchesInBar = false },
                )
            } else {
                GalleryTopBar(
                    onSearch = { searchesInBar = true }.takeIf { fieldIsGone },
                    onOpenSavedList = onOpenSavedList,
                    onBack = onBack,
                    kinds = if (isLow) {
                        { place ->
                            val kind = search.request.kind
                            KindRow(kind, onSelect = { ask { showKind(it) } }, place, isEdgeToEdge = false)
                        }
                    } else {
                        null
                    },
                )
            }
        },
    ) {
        GalleryGrid(search = search, grid = grid, onAsk = ask, onOpen = onOpen)
    }
}

/**
 * The list of a low window has no search field, so turning the phone adds or drops its first item, and the grid would
 * keep to the item it showed. A list that was at its top goes to the new one.
 */
@Composable
private fun StayAtTheTop(grid: LazyGridState, isLow: Boolean) {
    var wasLow by rememberSaveable { mutableStateOf(isLow) }
    LaunchedEffect(isLow) {
        if (isLow != wasLow && grid.firstVisibleItemIndex <= 1) grid.scrollToItem(0)
        wasLow = isLow
    }
}
