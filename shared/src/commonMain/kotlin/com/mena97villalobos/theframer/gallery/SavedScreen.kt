package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.screenGutter

/** The artworks the user saved, newest first. */
@Composable
internal fun SavedScreen(
    saved: SavedArtworks,
    onOpen: (Artwork) -> Unit,
    onBrowse: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artworks by saved.saved.collectAsState()
    val isLoaded by saved.isLoaded.collectAsState()
    ScreenScaffold(
        modifier = modifier,
        topBar = { TopBar(title = "Saved", navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
    ) {
        if (artworks.isNotEmpty()) {
            ArtGrid {
                items(artworks, key = { it.key }) { artwork -> ArtworkTile(artwork, onOpen) }
            }
        } else if (isLoaded) {
            NothingSaved(onBrowse)
        }
    }
}

/** Scrolls, because in large text it is taller than a phone on its side. */
@Composable
private fun NothingSaved(onBrowse: () -> Unit) {
    EmptyState(
        title = "No saved pictures yet",
        body = "Tap the star on a picture to keep it here.",
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(bodyInsets)
            .padding(horizontal = screenGutter, vertical = DesignSpace.s8),
        primaryLabel = "Browse the gallery",
        onPrimary = onBrowse,
    )
}
