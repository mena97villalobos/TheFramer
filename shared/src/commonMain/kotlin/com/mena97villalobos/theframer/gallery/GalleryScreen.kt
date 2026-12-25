package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import com.mena97villalobos.designsystem.component.ScreenScaffold
import kotlinx.coroutines.launch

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
    val searchIsGone by remember(grid) { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    val focus = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // What asks for something new shows its list from the start, whatever was on the screen before.
    val change: (GallerySearch.() -> Unit) -> Unit = { step ->
        val before = search.request
        search.step()
        if (search.request != before) grid.requestScrollToItem(0)
    }
    val ask: (GallerySearch.() -> Unit) -> Unit = { step ->
        focus.clearFocus()
        searchesInBar = false
        change(step)
    }
    val backToTheField: () -> Unit = {
        scope.launch {
            grid.animateScrollToItem(0)
            searchFocus.requestFocus()
        }
    }
    ScreenScaffold(
        modifier = modifier,
        keyboardAware = true,
        topBar = {
            when {
                isLow && searchesInBar -> GallerySearchBar(
                    text = search.field,
                    onType = { text -> change { type(text) } },
                    onSubmit = { ask { submit() } },
                    onClose = { ask { leaveUnsent() } },
                )

                isLow -> GalleryTopBar(
                    onSearch = { searchesInBar = true },
                    onOpenSavedList = onOpenSavedList,
                    onBack = onBack,
                    kinds = { place ->
                        val kind = search.request.kind
                        KindRow(kind, onSelect = { ask { showKind(it) } }, place, isEdgeToEdge = false)
                    },
                )

                else -> GalleryTopBar(backToTheField.takeIf { searchIsGone }, onOpenSavedList, onBack, kinds = null)
            }
        },
    ) {
        GalleryGrid(search = search, grid = grid, searchFocus = searchFocus, onAsk = ask, onOpen = onOpen)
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
