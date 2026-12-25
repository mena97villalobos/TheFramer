package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.fit.catchingFailure
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Toasts
import com.mena97villalobos.theframer.kit.TvViewState
import com.mena97villalobos.theframer.kit.screenGutter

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
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    toasts: Toasts? = null,
) {
    val view = remember(artwork.key) { TvViewState() }
    val sideBySide = LocalWindowInfo.current.containerSize.let { it.width > it.height }
    val browser = LocalUriHandler.current
    val openPage: () -> Unit = {
        catchingFailure { browser.openUri(artwork.objectUrl) }
            .onFailure { toasts?.show("No app on this phone can open the page.") }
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
                actions = { SaveButton(artwork, saved, toasts) },
            )
        },
        bottomBar = if (sideBySide) {
            null
        } else {
            { actions(Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12)) }
        },
    ) {
        if (sideBySide) {
            ArtworkBeside(artwork, view, openPage, actions)
        } else {
            ArtworkUpright(artwork, view, openPage)
        }
    }
}

@Composable
private fun ArtworkUpright(artwork: Artwork, view: TvViewState, onOpenPage: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ArtworkPicture(artwork, view)
        Column(
            modifier = Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            PictureSwitch(view)
            CropNote(view)
            ArtworkCaption(artwork)
            ArtworkDetails(artwork, onOpenPage)
        }
    }
}

@Composable
private fun CropNote(view: TvViewState) {
    view.crop?.let { cropNote(it.percent) }?.let { SectionBlurb(it) }
}

/**
 * The picture is as large as leaves room for its switch, and the text scrolls next to it. The buttons come before the
 * facts, to be in reach at once.
 */
@Composable
private fun ArtworkBeside(
    artwork: Artwork,
    view: TvViewState,
    onOpenPage: () -> Unit,
    actions: @Composable (Modifier) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(bodyInsets).padding(horizontal = screenGutter),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s24),
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(bottom = DesignSpace.s12),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            ArtworkPicture(artwork, view, Modifier.weight(1f, fill = false))
            PictureSwitch(view)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            ArtworkCaption(artwork)
            actions(Modifier)
            CropNote(view)
            ArtworkDetails(artwork, onOpenPage)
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
