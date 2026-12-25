package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.ArtTile
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter

private const val WIDE_GRID_FACTOR = 14
private const val TILE_FACTOR = 4
private const val LARGE_TEXT_TILE_FACTOR = 6
private const val UPRIGHT_COLUMNS = 2

/** From this width on, a phone lying on its side or a tablet, the grid takes as many tiles as fit. */
private val WideGrid = DesignSpace.s40 * WIDE_GRID_FACTOR
private val TileMinWidth = DesignSpace.s40 * TILE_FACTOR
private val LargeTextTileMinWidth = DesignSpace.s40 * LARGE_TEXT_TILE_FACTOR

/**
 * Two columns on a phone held upright, one when the text is so large that a title needs the whole width, and as many
 * as fit in a wide window. Not simply as many as fit: a narrow phone would then fall to one column.
 */
private data class ArtCells(private val largeText: Boolean) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val cells = when {
            availableSize >= WideGrid.roundToPx() ->
                GridCells.Adaptive(if (largeText) LargeTextTileMinWidth else TileMinWidth)

            largeText -> GridCells.Fixed(1)

            else -> GridCells.Fixed(UPRIGHT_COLUMNS)
        }
        return with(cells) { calculateCrossAxisCellSizes(availableSize, spacing) }
    }
}

/** The grid of artworks the gallery and Saved share. It runs under the gesture bar and ends above it. */
@Composable
internal fun ArtGrid(
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    content: LazyGridScope.() -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val safe = bodyInsets.asPaddingValues()
    LazyVerticalGrid(
        columns = ArtCells(largeText),
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(
            // Nothing at the top: the bar over it keeps its own distance.
            start = screenGutter + safe.calculateStartPadding(direction),
            end = screenGutter + safe.calculateEndPadding(direction),
            bottom = DesignSpace.s24 + safe.calculateBottomPadding(),
        ),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        content = content,
    )
}

/** [artwork] as a tile that opens it. */
@Composable
internal fun ArtworkTile(artwork: Artwork, onOpen: (Artwork) -> Unit, modifier: Modifier = Modifier) {
    ArtTile(
        title = artwork.shownTitle,
        support = artwork.artist,
        model = artwork.thumbnailUrl,
        onClick = { onOpen(artwork) },
        modifier = modifier,
        titleLines = tileTitleLines,
    )
}

/** The lines of a tile's title. In a low window the second one would push the first row's last line off the screen. */
internal val tileTitleLines: Int
    @Composable @ReadOnlyComposable
    get() = if (lowWindow && !largeText) 1 else 2
