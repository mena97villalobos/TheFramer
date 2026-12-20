package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.chip.StatusChip
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.component.SelectableTile
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.icons.rememberDesignIcon
import com.mena97villalobos.designsystem.overlay.ModalDialog
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.gallery.SheetHeader

private const val TILES_PER_ROW = 2
private const val PANEL_RATIO = FramePanel.WIDTH.toFloat() / FramePanel.HEIGHT

/** What the "On the TV" section has open: one picture's sheet, or the delete confirmation for some ids. */
internal data class LibraryOverlay(val openPicture: String? = null, val confirmDelete: List<String> = emptyList())

/** My Photos on the TV as a grid. Tap a picture for its actions; long-press to pick several and delete them. */
@Composable
internal fun LibrarySection(
    state: TvLibraryState,
    library: TvLibraryController,
    overlay: LibraryOverlay,
    onOverlay: (LibraryOverlay) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("On the TV")
        when (val listing = state.listing) {
            LibraryListing.Idle -> Unit

            LibraryListing.Loading -> Waiting("Reading My Photos from the TV...")

            is LibraryListing.Failed -> InfoBanner(
                tone = StatusTone.Danger,
                icon = DesignIcons.Warning,
                title = "Could not read the TV's pictures",
                text = listing.message,
                actionLabel = "Try again",
                onAction = library::refresh,
            )

            is LibraryListing.Loaded -> LoadedLibrary(state, listing, library, onOverlay)
        }
        state.notice?.let { NoticeBanner(it) }
    }
    val loaded = state.listing as? LibraryListing.Loaded ?: return
    overlay.openPicture?.let { id ->
        val picture = loaded.pictures.firstOrNull { it.contentId == id }
        if (picture == null) {
            onOverlay(overlay.copy(openPicture = null))
        } else {
            PictureSheet(picture, loaded.thumbnails[id], state, library, overlay, onOverlay)
        }
    }
    if (overlay.confirmDelete.isNotEmpty()) DeleteDialog(overlay, library, onOverlay)
}

@Composable
private fun LoadedLibrary(
    state: TvLibraryState,
    listing: LibraryListing.Loaded,
    library: TvLibraryController,
    onOverlay: (LibraryOverlay) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        if (listing.pictures.isEmpty()) {
            SectionBlurb("My Photos on the TV is empty. Pictures you send from this app land there.", subdued = true)
            return@Column
        }
        SectionBlurb(
            "${countText(listing.pictures.size)} in My Photos. Tap one to show it or change it; " +
                "touch and hold to pick several.",
            subdued = true,
        )
        PictureGrid(state, listing, library, onOverlay)
        if (!listing.thumbnailsDone) Waiting("Loading thumbnails...")
        // Below the grid, so starting a selection does not move the tile under the finger.
        if (state.selected.isNotEmpty()) {
            SelectionBar(state, library, onOverlay)
        } else {
            OutlineButton("Read the list again", library::refresh, Modifier.fillMaxWidth(), enabled = !state.busy)
        }
    }
}

@Composable
private fun PictureGrid(
    state: TvLibraryState,
    listing: LibraryListing.Loaded,
    library: TvLibraryController,
    onOverlay: (LibraryOverlay) -> Unit,
) {
    val selecting = state.selected.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
        listing.pictures.chunked(TILES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
                row.forEach { picture ->
                    PictureTile(
                        picture = picture,
                        thumbnail = listing.thumbnails[picture.contentId],
                        thumbnailsDone = listing.thumbnailsDone,
                        selected = picture.contentId in state.selected,
                        selecting = selecting,
                        onClick = {
                            if (selecting) {
                                library.toggleSelected(picture.contentId)
                            } else {
                                onOverlay(LibraryOverlay(openPicture = picture.contentId))
                            }
                        },
                        onLongClick = { library.toggleSelected(picture.contentId) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(TILES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SelectionBar(state: TvLibraryState, library: TvLibraryController, onOverlay: (LibraryOverlay) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s8)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            SectionBlurb("${state.selected.size} picked", Modifier.weight(1f))
            TextActionButton("Clear", library::clearSelection)
        }
        val danger = LocalDesignColors.current.Danger
        OutlineButton(
            text = "Delete ${countText(state.selected.size)} from the TV",
            onClick = { onOverlay(LibraryOverlay(confirmDelete = state.selected.toList())) },
            enabled = !state.busy,
            borderColor = danger,
            textColor = danger,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PictureTile(
    picture: TvPicture,
    thumbnail: ByteArray?,
    thumbnailsDone: Boolean,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectableTile(
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        selecting = selecting,
        onClickLabel = if (selecting) "Pick" else "Open",
        onLongClickLabel = "Pick several",
        badge = if (picture.inSlideshow) {
            { StatusChip(StatusTone.Info, "Slideshow", Modifier.padding(DesignSpace.s4), icon = DesignIcons.Star) }
        } else {
            null
        },
        modifier = modifier.aspectRatio(PANEL_RATIO),
    ) {
        Thumbnail(thumbnail, thumbnailsDone, description = "Picture ${picture.contentId} on the TV")
    }
}

@Composable
private fun Thumbnail(bytes: ByteArray?, done: Boolean, description: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            bytes != null -> AsyncImage(
                model = bytes,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            done -> Image(
                imageVector = rememberDesignIcon(DesignIcons.Image),
                contentDescription = "$description, no thumbnail",
                colorFilter = ColorFilter.tint(LocalDesignColors.current.TextMuted),
                modifier = Modifier.size(DesignIconSize.bar),
            )

            else -> LoadingSpinner(contentDescription = null)
        }
    }
}

@Composable
private fun PictureSheet(
    picture: TvPicture,
    thumbnail: ByteArray?,
    state: TvLibraryState,
    library: TvLibraryController,
    overlay: LibraryOverlay,
    onOverlay: (LibraryOverlay) -> Unit,
) {
    val close = { onOverlay(overlay.copy(openPicture = null)) }
    BottomSheet(onDismiss = close, wrapContent = true, scrollable = true, paneTitle = "Picture on the TV") {
        // BottomSheet draws the drag handle and SheetScaffold would draw a second, as in the gallery's sheet.
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = DesignSpace.s24),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            SheetHeader(title = "Picture on the TV", onClose = close)
            SectionCard {
                Thumbnail(
                    thumbnail,
                    done = true,
                    description = "Picture ${picture.contentId} on the TV",
                    modifier = Modifier.fillMaxWidth().aspectRatio(PANEL_RATIO),
                )
            }
            sentLabel(picture.imageDate)?.let { SectionBlurb(it, subdued = true) }
            SettingsGroup {
                SettingsSwitchRow(
                    title = "In my picked slideshow",
                    support = "Adds it to the TV's Favourites, which the picked slideshow goes through.",
                    checked = picture.inSlideshow,
                    onCheckedChange = { library.setInSlideshow(picture.contentId, it) },
                    enabled = !state.busy,
                )
            }
            SolidButton(
                text = "Show on the TV now",
                onClick = { library.show(picture.contentId) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            state.notice?.let { NoticeBanner(it) }
            val danger = LocalDesignColors.current.Danger
            OutlineButton(
                text = "Delete from the TV",
                onClick = { onOverlay(LibraryOverlay(confirmDelete = listOf(picture.contentId))) },
                enabled = !state.busy,
                borderColor = danger,
                textColor = danger,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DeleteDialog(overlay: LibraryOverlay, library: TvLibraryController, onOverlay: (LibraryOverlay) -> Unit) {
    val ids = overlay.confirmDelete
    ModalDialog(
        title = "Delete ${countText(ids.size)} from the TV?",
        body = "They go from My Photos on the TV and cannot be brought back from there. " +
            "Pictures you fitted stay on this phone.",
        confirmLabel = "Delete",
        dismissLabel = "Cancel",
        destructive = true,
        onConfirm = {
            library.delete(ids)
            onOverlay(LibraryOverlay())
        },
        onDismiss = { onOverlay(overlay.copy(confirmDelete = emptyList())) },
    )
}

/** A notice under a section, in the tone the controller gave it. */
@Composable
internal fun NoticeBanner(notice: TvNotice) {
    when (notice.tone) {
        NoticeTone.Done -> InfoBanner(StatusTone.Ok, DesignIcons.Check, notice.message)
        NoticeTone.Unsure -> InfoBanner(StatusTone.Warn, DesignIcons.Info, notice.message)
        NoticeTone.Failed -> InfoBanner(StatusTone.Danger, DesignIcons.Warning, notice.message)
    }
}

private fun countText(count: Int): String = if (count == 1) "1 picture" else "$count pictures"
