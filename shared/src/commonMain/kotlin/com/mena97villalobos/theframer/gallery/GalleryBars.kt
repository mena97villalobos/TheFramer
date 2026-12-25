package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.mena97villalobos.designsystem.button.CircleIconButton
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.input.SearchField
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.kit.screenGutter

/** How much wider than the title the kinds next to it are. The title has to stay whole, also in large text. */
private const val KINDS_SHARE = 3.4f

/**
 * The gallery's bar, which stays while everything under it scrolls. [onSearch] is null while the search field itself is
 * in view. [kinds] stand next to the title where the window is too low for a row of their own.
 */
@Composable
internal fun GalleryTopBar(
    onSearch: (() -> Unit)?,
    onOpenSavedList: () -> Unit,
    onBack: () -> Unit,
    kinds: (@Composable (Modifier) -> Unit)?,
) {
    TopBar(
        title = "Gallery",
        navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
        actions = {
            kinds?.invoke(Modifier.weight(KINDS_SHARE))
            if (onSearch != null) GhostIconButton(DesignIcons.Search, "Search", onSearch)
            // In words: a star is what saves a picture, on its own screen.
            TextActionButton("Saved", onOpenSavedList)
        },
    )
}

/**
 * The bar while the user searches from a place where the list's own field is not in view. It opens empty, for a new
 * search: with the last one in it, the cursor would stand in front of that. The list stays as it is until [onSearch].
 */
@Composable
internal fun GallerySearchBar(onSearch: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    PlatformBackHandler(enabled = true, onBack = onClose)
    Row(
        // Laid out as the bar it takes the place of.
        modifier = Modifier.fillMaxWidth().padding(horizontal = screenGutter, vertical = DesignSpace.s10),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(DesignIcons.Back, "Close search", onClose)
        GallerySearchField(
            text = text,
            onType = { text = it },
            onSearch = { onSearch(text) },
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
    }
}

/** Where the user types what to look for; [onSearch] runs on the keyboard's search key. */
@Composable
internal fun GallerySearchField(
    text: String,
    onType: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SearchField(
        value = text,
        onValueChange = onType,
        fieldName = "Search the gallery",
        clearLabel = "Clear search",
        modifier = modifier,
        placeholder = "Search artists, titles, places",
        onSearch = onSearch,
    )
}
