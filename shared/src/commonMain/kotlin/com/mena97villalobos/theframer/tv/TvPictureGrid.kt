package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.chip.StatusChip
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.SelectableTile
import com.mena97villalobos.designsystem.core.shimmer
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter

private const val PORTRAIT_COLUMNS = 2
private const val LOADING_TILES = 6

/** How faint a picture is that nothing can be done with just now. */
internal const val AWAY_ALPHA = 0.5f
private const val WIDE_TILE_STEPS = 4
private val WideTile = DesignSpace.s40 * WIDE_TILE_STEPS

/** The columns of a grid of pictures on the TV or for it: two, and as many as fit when the phone lies on its side. */
@Composable
internal fun pictureColumns(): GridCells = if (wideWindow) {
    GridCells.Adaptive(
        WideTile,
    )
} else {
    GridCells.Fixed(PORTRAIT_COLUMNS)
}

/** An item as wide as the whole grid. */
internal fun LazyGridScope.wideItem(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/**
 * What is on the TV. Tap a picture for its actions; touch and hold, or Select, to pick several. While the TV is not
 * [connected] the grid is dimmed: the pictures can be looked at, not changed.
 */
@Composable
internal fun TvPictureGrid(
    state: TvLibraryState,
    library: TvLibraryController,
    connected: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listing = state.loaded ?: return
    // Without a connection no more will come.
    val thumbnailsDone = listing.thumbnailsDone || !connected
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val selecting = picking || state.selected.isNotEmpty()
    val stop = {
        picking = false
        library.clearSelection()
    }
    PlatformBackHandler(enabled = selecting, onBack = stop)
    LazyVerticalGrid(
        columns = pictureColumns(),
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = screenGutter, vertical = DesignSpace.s8),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
    ) {
        state.notice?.takeIf { it.tone != NoticeTone.Done }?.let { notice ->
            wideItem("notice") { NoticeBanner(notice) }
        }
        if (listing.pictures.isEmpty()) {
            wideItem("empty") { NoPictures(onAdd.takeIf { connected }) }
        } else {
            wideItem("count") {
                CountLine(
                    count = listing.pictures.size,
                    picking = picking,
                    onSelect = { picking = true }.takeIf { connected && !selecting },
                    onStop = stop,
                )
            }
        }
        itemsIndexed(listing.pictures, key = { _, picture -> "picture:${picture.contentId}" }) { index, picture ->
            PictureTile(
                picture = picture,
                spoken = picture.spokenTitle(index + 1, listing.pictures.size),
                thumbnail = listing.thumbnails[picture.contentId],
                thumbnailsDone = thumbnailsDone,
                selected = picture.contentId in state.selected,
                selecting = selecting,
                onClick = {
                    if (selecting) library.toggleSelected(picture.contentId) else opened = picture.contentId
                    // From the first picture on, the selection itself keeps the grid selecting.
                    picking = false
                },
                onLongClick = { library.toggleSelected(picture.contentId) }.takeIf { connected },
                modifier = Modifier.alpha(if (connected) 1f else AWAY_ALPHA),
            )
        }
        wideItem("end") { Box(Modifier.navigationBarsPadding()) }
    }
    val picture = listing.pictures.firstOrNull { it.contentId == opened }
    if (picture != null) {
        TvPictureSheet(
            picture = picture,
            thumbnail = listing.thumbnails[picture.contentId],
            thumbnailsDone = thumbnailsDone,
            state = state,
            library = library,
            connected = connected,
            onClose = { opened = null },
        )
    }
}

/**
 * "12 pictures", and the button that does what touch and hold does. As high without the button as with it, so that the
 * tiles stay where they are when a selection starts.
 */
@Composable
private fun CountLine(count: Int, picking: Boolean, onSelect: (() -> Unit)?, onStop: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = LocalDesignMetrics.current.touchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = if (picking) "Tap the pictures to select" else pictureCount(count),
            modifier = Modifier.weight(1f).semantics { heading() },
            style = sansStyle(DesignTypeScale.body, FontWeight.Medium),
        )
        when {
            picking -> TextActionButton("Cancel", onStop)
            onSelect != null -> TextActionButton("Select", onSelect)
        }
    }
}

@Composable
private fun NoPictures(onAdd: (() -> Unit)?) {
    EmptyState(
        title = "No pictures on the TV yet",
        body = "Pictures you send show up here.",
        primaryLabel = onAdd?.let { "Add pictures" },
        onPrimary = onAdd,
    )
}

/** The grid's shape while the TV is asked for its list. */
@Composable
internal fun LoadingPictures(modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = pictureColumns(),
        modifier = modifier.fillMaxSize().semantics {
            contentDescription = "Reading the pictures on the TV"
            liveRegion = LiveRegionMode.Polite
        },
        userScrollEnabled = false,
        contentPadding = PaddingValues(horizontal = screenGutter, vertical = DesignSpace.s8),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
    ) {
        items(LOADING_TILES) { PulsingWell(Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT)) }
    }
}

@Composable
private fun PulsingWell(modifier: Modifier = Modifier) {
    val corner = RoundedCornerShape(LocalDesignMetrics.current.radiusTile)
    Box(modifier.shimmer().clip(corner).background(LocalDesignColors.current.NeutralFill))
}

@Composable
private fun PictureTile(
    picture: TvPicture,
    spoken: String,
    thumbnail: ByteArray?,
    thumbnailsDone: Boolean,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SelectableTile(
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        selecting = selecting,
        onClickLabel = if (selecting) "Select" else "Open",
        onLongClickLabel = "Select several",
        badge = if (picture.inSlideshow) ({ PictureBadge(FramerIcons.Heart, "My pick") }) else null,
        modifier = modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT),
    ) {
        TvThumbnail(picture, thumbnail, thumbnailsDone, Modifier.fillMaxSize(), spoken)
    }
}

/** A mark on a picture: [icon] and [text], or the glyph alone where large text would cut the words. */
@Composable
internal fun PictureBadge(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val inset = modifier.padding(DesignSpace.s4)
    if (largeText) {
        val colors = LocalDesignColors.current
        Box(inset.clip(CircleShape).background(colors.InverseSurface).padding(DesignSpace.s6)) {
            Glyph(icon, text, size = DesignIconSize.inline, tint = colors.OnInverseSurface)
        }
    } else {
        StatusChip(StatusTone.Info, text, inset, icon = icon)
    }
}

/** A picture on the TV, small: pulsing until its [bytes] arrive, and a plain glyph when [done] and there are none. */
@Composable
internal fun TvThumbnail(
    picture: TvPicture,
    bytes: ByteArray?,
    done: Boolean,
    modifier: Modifier = Modifier,
    spoken: String = picture.displayTitle,
) {
    if (bytes != null) {
        val context = LocalPlatformContext.current
        // Named for the memory cache, which has no key for bytes, so scrolling back does not decode it again. By its
        // content and not by its id alone, which the TV may give to another picture one day.
        val request = remember(picture.contentId, bytes) {
            val key = "tv:${picture.contentId}:${bytes.contentHashCode()}"
            ImageRequest.Builder(context).data(bytes).memoryCacheKey(key).build()
        }
        Picture(request, spoken, modifier)
    } else {
        Box(modifier.semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
            if (done) {
                Glyph(DesignIcons.Image, contentDescription = null, tint = LocalDesignColors.current.TextSubtler)
            } else {
                PulsingWell(Modifier.fillMaxSize())
            }
        }
    }
}
