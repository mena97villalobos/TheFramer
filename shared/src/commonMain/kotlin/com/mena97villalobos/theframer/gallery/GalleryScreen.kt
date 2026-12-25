package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.mena97villalobos.designsystem.chip.FilterRail
import com.mena97villalobos.designsystem.chip.FilterRailItem
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.TileCard
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.input.SearchField
import com.mena97villalobos.designsystem.overlay.LocalOverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHostContent
import com.mena97villalobos.designsystem.overlay.inertBehindOverlays
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ImageSource

private val GalleryRequestSaver = listSaver<GalleryRequest, Any>(
    save = { listOf(it.source.name, it.query, it.attempt) },
    restore = {
        GalleryRequest(source = ArtSource.valueOf(it[0] as String), query = it[1] as String, attempt = it[2] as Int)
    },
)

private const val GRID_TILE_FACTOR = 4
private val GridMinTileWidth = DesignSpace.s40 * GRID_TILE_FACTOR

/** Browse free-to-use paintings, photographs and illustrations; [onPick] opens the chosen one in the fit editor. */
@Composable
fun GalleryScreen(
    saved: SavedArtworks,
    onBack: () -> Unit,
    onPick: (ImageSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sources = remember { availableSources() }
    val kinds = remember { availableKinds().map { Segment(it, it.label) } }
    val overlays = remember { OverlayHost() }
    var field by rememberSaveable { mutableStateOf("") }
    var request by rememberSaveable(stateSaver = GalleryRequestSaver) { mutableStateOf(GalleryRequest()) }
    var selected by remember { mutableStateOf<Artwork?>(null) }
    val kind = request.source.kind
    val content by produceState<GalleryContent>(GalleryContent.Loading, request) {
        value = GalleryContent.Loading
        value = collectionFor(request.source).load(request)
    }

    CompositionLocalProvider(LocalOverlayHost provides overlays) {
        ScreenScaffold(
            modifier = modifier,
            topBar = {
                TopBar(title = kind.title, navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack))
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().inertBehindOverlays(overlays),
                    verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = DesignSpace.s16),
                        verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
                    ) {
                        SegmentedPicker(
                            segments = kinds,
                            selected = kind,
                            // A new kind opens at its first source and keeps the search term.
                            onSelect = { picked ->
                                if (picked != kind) {
                                    request = GalleryRequest(sources.first { it.kind == picked }, request.query)
                                }
                            },
                        )
                        FilterRail(
                            items = sources.filter { it.kind == kind }
                                .map { FilterRailItem(key = it.name, label = it.label) },
                            selectedKey = request.source.name,
                            // Switching museum keeps the search term, so the same search runs in the next one.
                            onSelect = { key -> request = GalleryRequest(ArtSource.valueOf(key), request.query) },
                        )
                        SectionBlurb(text = "${kind.label} from ${request.source.creditName}", subdued = true)
                        SearchField(
                            value = field,
                            onValueChange = {
                                field = it
                                if (it.isBlank() && request.query.isNotBlank()) request = GalleryRequest(request.source)
                            },
                            fieldName = "Search ${kind.label.lowercase()}",
                            clearLabel = "Clear search",
                            placeholder = "Search ${request.source.label}",
                            onSearch = {
                                request = request.copy(query = field.trim(), attempt = request.attempt + 1)
                            },
                        )
                    }
                    GalleryBody(
                        content = content,
                        source = request.source,
                        searching = request.query.isNotBlank(),
                        onOpen = { selected = it },
                        onRetry = { request = request.copy(attempt = request.attempt + 1) },
                    )
                }
                selected?.let { artwork ->
                    ArtworkSheet(
                        artwork = artwork,
                        onDismiss = { selected = null },
                        onFit = { onPick(artwork.toImageSource()) },
                    )
                }
                OverlayHostContent(overlays)
            }
        }
    }
}

@Composable
private fun GalleryBody(
    content: GalleryContent,
    source: ArtSource,
    searching: Boolean,
    onOpen: (Artwork) -> Unit,
    onRetry: () -> Unit,
) {
    when (content) {
        GalleryContent.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingSpinner(contentDescription = "Loading ${source.kind.label.lowercase()}")
        }

        is GalleryContent.Failed -> Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DesignSpace.s16),
        ) {
            InfoBanner(
                tone = StatusTone.Danger,
                icon = DesignIcons.Warning,
                text = content.error.message(source),
                actionLabel = "Try again",
                onAction = onRetry,
            )
        }

        is GalleryContent.Loaded -> if (content.artworks.isEmpty()) {
            EmptyState(
                title = if (searching) "No ${source.kind.label.lowercase()} found" else "Nothing to show",
                body = if (searching) {
                    "Nothing free to use with an image matched that search."
                } else {
                    "${source.creditName} did not return any ${source.kind.label.lowercase()}."
                },
                primaryLabel = if (searching) null else "Try again",
                onPrimary = if (searching) null else onRetry,
            )
        } else {
            ArtworkGrid(content.artworks, onOpen)
        }
    }
}

@Composable
private fun ArtworkGrid(artworks: List<Artwork>, onOpen: (Artwork) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(GridMinTileWidth),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(DesignSpace.s16),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
    ) {
        items(artworks, key = { it.key }) { artwork ->
            TileCard(
                title = artwork.title,
                caption = artwork.artist,
                onClick = { onOpen(artwork) },
            ) {
                AsyncImage(
                    model = artwork.thumbnailUrl,
                    contentDescription = "${artwork.title}, ${artwork.artist}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
