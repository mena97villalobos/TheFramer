package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.overlay.Menu
import com.mena97villalobos.designsystem.overlay.MenuItem
import com.mena97villalobos.designsystem.overlay.menuAnchor
import com.mena97villalobos.designsystem.overlay.rememberMenuAnchor
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.fit.catchingFailure
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Toasts
import com.mena97villalobos.theframer.kit.TvViewState
import com.mena97villalobos.theframer.kit.landscape
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter

/** How much wider than the text beside it the picture is. */
private const val PICTURE_SHARE = 1.2f

private const val SWITCH_FACTOR = 7

/** The picture's switch in the top bar, with some air around its longer label. */
private val SwitchWidth = DesignSpace.s40 * SWITCH_FACTOR

/**
 * One artwork as the TV would show it, with its facts, saving it, and the two things to do with it. On a phone held
 * upright those two stay at the bottom; on its side there is no height to spare, and the text and the buttons stand
 * beside the picture. [toasts] says what saving did.
 */
@Composable
internal fun ArtworkScreen(
    artwork: Artwork,
    saved: SavedArtworks,
    onSend: () -> Unit,
    onAdjust: () -> Unit,
    onSearch: (GalleryStart) -> Unit,
    onSaveToPhotos: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    toasts: Toasts? = null,
) {
    val view = remember(artwork.key) { TvViewState() }
    val sideBySide = landscape
    val browser = LocalUriHandler.current
    val openPage: () -> Unit = {
        catchingFailure {
            // It comes from the source's answer: a web page, and no other app's link.
            require(artwork.objectUrl.startsWith("https://") || artwork.objectUrl.startsWith("http://"))
            browser.openUri(artwork.objectUrl)
        }.onFailure { toasts?.show("No app on this phone can open the page.") }
    }
    val actions: @Composable (Modifier) -> Unit = { place ->
        ButtonPair(
            firstLabel = "Send to TV",
            secondLabel = "Adjust",
            first = { label, slot -> SolidButton(label, onSend, slot, enabled = !view.hasFailed) },
            second = { label, slot -> OutlineButton(label, onAdjust, slot, contentPadX = DesignSpace.s12) },
            modifier = place,
        )
    }
    ScreenScaffold(
        modifier = modifier,
        topBar = {
            TopBar(
                title = "",
                navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
                actions = {
                    // Next to the picture there is no height for it, and this bar has no title.
                    if (sideBySide) PictureSwitch(view, if (largeText) Modifier else Modifier.width(SwitchWidth))
                    SaveButton(artwork, saved, toasts)
                    ArtworkMenu(onSaveToPhotos, onShare)
                },
            )
        },
        bottomBar = if (sideBySide) {
            null
        } else {
            { actions(Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12)) }
        },
    ) {
        if (sideBySide) {
            ArtworkBeside(artwork, view, onSearch, openPage, actions)
        } else {
            ArtworkUpright(artwork, view, onSearch, openPage)
        }
    }
}

@Composable
private fun ArtworkUpright(
    artwork: Artwork,
    view: TvViewState,
    onSearch: (GalleryStart) -> Unit,
    onOpenPage: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ArtworkPicture(artwork, view)
        Column(
            modifier = Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            PictureSwitch(view)
            CropNote(view)
            ArtworkCaption(artwork)
            Column {
                MoreByArtist(artwork, onSearch)
                ArtworkDetails(artwork, onOpenPage)
            }
        }
    }
}

@Composable
private fun CropNote(view: TvViewState) {
    view.crop?.let { cropNote(it.percent, always = view.showsWhole) }?.let { SectionBlurb(it) }
}

/** The text scrolls next to the picture. The buttons come before the facts, to be in reach at once. */
@Composable
private fun ArtworkBeside(
    artwork: Artwork,
    view: TvViewState,
    onSearch: (GalleryStart) -> Unit,
    onOpenPage: () -> Unit,
    actions: @Composable (Modifier) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(bodyInsets).padding(horizontal = screenGutter),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s24),
    ) {
        // In large text the buttons need the width more than the picture does.
        ArtworkPicture(artwork, view, Modifier.weight(if (largeText) 1f else PICTURE_SHARE))
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            ArtworkCaption(artwork)
            actions(Modifier)
            CropNote(view)
            Column {
                MoreByArtist(artwork, onSearch)
                ArtworkDetails(artwork, onOpenPage)
            }
        }
    }
}

/** Saves the artwork, or removes it with a way back to the place it had. */
@Composable
private fun SaveButton(artwork: Artwork, saved: SavedArtworks, toasts: Toasts?) {
    val all by saved.saved.collectAsState()
    val place = all.indexOfFirst { it.key == artwork.key }
    val isSaved = place >= 0
    val colors = LocalDesignColors.current
    GhostIconButton(
        icon = if (isSaved) FramerIcons.StarFilled else DesignIcons.Star,
        contentDescription = if (isSaved) "Remove from saved" else "Save this picture",
        onClick = {
            saved.toggle(artwork)
            if (isSaved) {
                toasts?.show("Removed", actionLabel = "Undo") { saved.restore(artwork, place) }
            } else {
                toasts?.show("Saved")
            }
        },
        tint = if (isSaved) colors.Accent else colors.Ink,
    )
}

/** What else can be done with the picture, as the TV would get it: keep a copy, or hand it to another app. */
@Composable
private fun ArtworkMenu(onSaveToPhotos: () -> Unit, onShare: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()
    val choose: (() -> Unit) -> Unit = { action ->
        isOpen = false
        action()
    }
    GhostIconButton(FramerIcons.More, "More", { isOpen = true }, Modifier.menuAnchor(anchor))
    if (isOpen) {
        Menu(anchor, onDismiss = { isOpen = false }, paneTitle = "More") {
            MenuItem("Save to Photos", { choose(onSaveToPhotos) }, icon = FramerIcons.Save)
            MenuItem("Share", { choose(onShare) }, icon = FramerIcons.Share)
        }
    }
}
