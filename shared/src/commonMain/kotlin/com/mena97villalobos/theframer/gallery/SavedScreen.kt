package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import com.mena97villalobos.theframer.kit.ArtTile
import com.mena97villalobos.theframer.kit.screenGutter

private const val TILES_PER_ROW = 2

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
    ScreenScaffold(
        modifier = modifier,
        topBar = { TopBar(title = "Saved", navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
    ) {
        if (artworks.isEmpty()) {
            EmptyState(
                title = "No saved pictures yet",
                body = "Tap the star on a picture to keep it here.",
                primaryLabel = "Browse the gallery",
                onPrimary = onBrowse,
                modifier = Modifier.padding(screenGutter),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(TILES_PER_ROW),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = screenGutter, vertical = DesignSpace.s16),
                horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
            ) {
                items(artworks, key = { it.key }) { artwork ->
                    ArtTile(artwork.title, artwork.artist, artwork.thumbnailUrl, { onOpen(artwork) })
                }
            }
        }
    }
}
