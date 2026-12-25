package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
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
    val grid = rememberLazyGridState()
    val focus = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    ScreenScaffold(
        modifier = modifier,
        keyboardAware = true,
        topBar = {
            GalleryTopBar(
                grid = grid,
                onSearch = {
                    scope.launch {
                        grid.animateScrollToItem(0)
                        searchFocus.requestFocus()
                    }
                },
                onOpenSavedList = onOpenSavedList,
                onBack = onBack,
            )
        },
    ) {
        GalleryGrid(
            search = search,
            grid = grid,
            searchFocus = searchFocus,
            onAsk = { change ->
                // Closes the keyboard, and shows the new list from its start whatever was on the screen before.
                focus.clearFocus()
                search.change()
                grid.requestScrollToItem(0)
            },
            onOpen = onOpen,
        )
    }
}

/** The bar stays while everything under it scrolls. A way back to the search field shows once that has gone. */
@Composable
private fun GalleryTopBar(grid: LazyGridState, onSearch: () -> Unit, onOpenSavedList: () -> Unit, onBack: () -> Unit) {
    val searchIsGone by remember(grid) { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    TopBar(
        title = "Gallery",
        navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
        actions = {
            if (searchIsGone) GhostIconButton(DesignIcons.Search, "Search", onSearch)
            GhostIconButton(DesignIcons.Star, "Saved pictures", onOpenSavedList)
        },
    )
}
