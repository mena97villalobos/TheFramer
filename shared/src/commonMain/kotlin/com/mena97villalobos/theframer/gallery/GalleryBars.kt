package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.mena97villalobos.designsystem.button.CircleIconButton
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.input.SearchField
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter

/** How much wider than the title the kinds next to it are. The title has to stay whole. */
private const val KINDS_SHARE = 3.4f
private const val KINDS_SHARE_LARGE_TEXT = 2.3f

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
    val kindsShare = if (largeText) KINDS_SHARE_LARGE_TEXT else KINDS_SHARE
    TopBar(
        title = "Gallery",
        navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
        actions = {
            kinds?.invoke(Modifier.weight(kindsShare))
            if (onSearch != null) GhostIconButton(DesignIcons.Search, "Search", onSearch)
            GhostIconButton(DesignIcons.Star, "Saved pictures", onOpenSavedList)
        },
    )
}

/** The bar of a low window while the user searches: in the list, the field would lie under the keyboard. */
@Composable
internal fun GallerySearchBar(text: String, onType: (String) -> Unit, onSubmit: () -> Unit, onClose: () -> Unit) {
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
        GallerySearchField(text, onType, onSubmit, Modifier.weight(1f).focusRequester(focus))
    }
}

/** Where the user types what to look for; [onSubmit] runs on the keyboard's search key. */
@Composable
internal fun GallerySearchField(
    text: String,
    onType: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SearchField(
        value = text,
        onValueChange = onType,
        fieldName = "Search the gallery",
        clearLabel = "Clear search",
        modifier = modifier,
        placeholder = "Search artists, titles, places",
        onSearch = onSubmit,
    )
}
