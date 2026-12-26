package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.mena97villalobos.designsystem.overlay.ModalDialog
import com.mena97villalobos.designsystem.overlay.menuAnchor
import com.mena97villalobos.designsystem.overlay.rememberMenuAnchor
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.core.formatDateTime
import com.mena97villalobos.theframer.core.rememberShareImage
import com.mena97villalobos.theframer.core.shownTitle
import com.mena97villalobos.theframer.core.untitledName
import com.mena97villalobos.theframer.fit.catchingFailure
import com.mena97villalobos.theframer.fit.saveToPhotos
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.landscape
import com.mena97villalobos.theframer.kit.screenGutter
import com.mena97villalobos.theframer.kit.sideInsets
import com.mena97villalobos.theframer.send.SendRequest

private const val LANDSCAPE_PICTURE_PANE = 0.55f

/** A picture exported before: send it again, adjust it when what it was made from can still be opened, or let it go. */
@Composable
internal fun KeptScreen(
    image: ExportedImage,
    services: AppServices,
    navigator: Navigator,
    modifier: Modifier = Modifier,
) {
    // The oldest exports make room for new ones, so the file behind a restored screen can be gone.
    var gone by remember(image.path) { mutableStateOf(false) }
    val beside = landscape
    val buttons: @Composable (Modifier) -> Unit = { slot ->
        KeptButtons(
            onSend = { services.send.send(image.toSendRequest()) },
            onAdjust = image.source?.let { source -> { navigator.push(Route.Fit(source, kept = image.adjustment)) } },
            enabled = !gone,
            modifier = slot,
        )
    }
    val pinned: @Composable ColumnScope.() -> Unit = {
        buttons(Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12))
    }
    ScreenScaffold(
        modifier = modifier,
        topBar = {
            TopBar(
                title = "",
                navigation = TopBarNavigation(DesignIcons.Back, "Back", navigator.pop),
                actions = { if (!gone) KeptMenu(image, services, onDelete = navigator.pop) },
            )
        },
        // In landscape a pinned bar would leave the picture a strip; the buttons go beside it instead.
        bottomBar = pinned.takeUnless { beside },
    ) {
        if (beside) {
            Row(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(sideInsets).padding(horizontal = screenGutter),
                horizontalArrangement = Arrangement.spacedBy(DesignSpace.s24),
            ) {
                val corners = RoundedCornerShape(LocalDesignMetrics.current.radiusCard)
                KeptPicture(image, gone, { gone = true }, Modifier.weight(LANDSCAPE_PICTURE_PANE).clip(corners))
                Column(
                    modifier = Modifier
                        .weight(1f - LANDSCAPE_PICTURE_PANE)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    verticalArrangement = Arrangement.spacedBy(DesignSpace.s20),
                ) {
                    KeptFacts(image)
                    buttons(Modifier)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                KeptPicture(image, gone, { gone = true }, Modifier.fillMaxWidth())
                KeptFacts(image, Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s16))
            }
        }
    }
}

@Composable
private fun KeptPicture(image: ExportedImage, gone: Boolean, onFail: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalDesignColors.current
    val well = modifier.aspectRatio(PANEL_ASPECT)
    if (gone) {
        Box(well.background(colors.NeutralFill).padding(DesignSpace.s24), contentAlignment = Alignment.Center) {
            BasicText(
                text = "This picture is no longer on this phone.",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = sansStyle(DesignTypeScale.body, color = colors.TextSubtler).copy(textAlign = TextAlign.Center),
            )
        }
    } else {
        Picture(image.fileUrl(), image.spokenTitle(), well, onFail = onFail)
    }
}

/** Whose picture it is and when the phone made it. */
@Composable
private fun KeptFacts(image: ExportedImage, modifier: Modifier = Modifier) {
    val credit = image.credit
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s8)) {
        BasicText(
            text = image.displayTitle(),
            modifier = Modifier.semantics { heading() },
            style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
        )
        if (credit != null) {
            val byline = listOf(credit.artist, credit.date).filter { it.isNotBlank() }.joinToString(", ")
            if (byline.isNotEmpty()) SectionBlurb(byline)
            SectionBlurb(credit.source, subdued = true)
        }
        // Not "made": next to a painting that reads as the painting's own date.
        if (image.savedAtMillis > 0) SectionBlurb("Kept ${formatDateTime(image.savedAtMillis)}", subdued = true)
    }
}

/** [onAdjust] is null when what the picture was made from cannot be opened again. */
@Composable
private fun KeptButtons(onSend: () -> Unit, onAdjust: (() -> Unit)?, enabled: Boolean, modifier: Modifier = Modifier) {
    if (onAdjust == null) {
        SolidButton("Send to TV", onSend, modifier.fillMaxWidth(), enabled = enabled)
    } else {
        ButtonPair(
            firstLabel = "Send to TV",
            secondLabel = "Adjust",
            first = { label, slot -> SolidButton(label, onSend, slot, enabled = enabled) },
            second = { label, slot -> OutlineButton(label, onAdjust, slot, contentPadX = DesignSpace.s12) },
            modifier = modifier,
        )
    }
}

@Composable
private fun KeptMenu(image: ExportedImage, services: AppServices, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()
    val share = rememberShareImage()
    GhostIconButton(FramerIcons.More, "More", { open = true }, Modifier.menuAnchor(anchor))
    if (open) {
        Menu(anchor, onDismiss = { open = false }, paneTitle = "More") {
            MenuItem(
                text = "Save to Photos",
                onClick = {
                    open = false
                    services.copyToPhotos(image)
                },
                icon = FramerIcons.Save,
            )
            MenuItem(
                text = "Share",
                onClick = {
                    open = false
                    share(image, image.displayTitle())
                },
                icon = FramerIcons.Share,
            )
            MenuItem(
                text = "Delete from this phone",
                onClick = {
                    open = false
                    asking = true
                },
                icon = DesignIcons.Trash,
                destructive = true,
            )
        }
    }
    if (asking) {
        ModalDialog(
            title = "Delete this picture?",
            body = "It stays on the TV if you sent it.",
            confirmLabel = "Delete",
            dismissLabel = "Keep",
            onConfirm = {
                asking = false
                services.exports.delete(image)
                services.toasts.show("Deleted from this phone")
                onDelete()
            },
            onDismiss = { asking = false },
            destructive = true,
        )
    }
}

/** Goes on when the screen is closed meanwhile; the toast says how it went. */
private fun AppServices.copyToPhotos(image: ExportedImage) = exports.keepGoing {
    catchingFailure { saveToPhotos(image) }
        .onSuccess { toasts.show("Saved to Photos, in the album TheFramer") }
        .onFailure { toasts.show((it as? PictureProblem)?.message ?: "Photos did not accept the picture. Try again.") }
}

/** The artwork's title, or a plain name for a picture without one. */
internal fun ExportedImage.displayTitle(): String = credit?.let { shownTitle(it.title) } ?: untitledName(hasNote)

/** Under the title: the artist, or the work's date when nobody knows the artist, or when this picture was made. */
internal fun ExportedImage.support(): String =
    listOfNotNull(credit?.artist, credit?.date).firstOrNull { it.isNotBlank() } ?: formatDateTime(savedAtMillis)

/** The picture in words, for a screen reader. */
internal fun ExportedImage.spokenTitle(): String =
    displayTitle() + credit?.artist?.takeIf { it.isNotBlank() }?.let { " by $it" }.orEmpty()

/** This file as the image loader takes it. */
internal fun ExportedImage.fileUrl(): String = "file://$path"

/** Sends this file as it is. */
internal fun ExportedImage.toSendRequest(): SendRequest = SendRequest(displayTitle(), fileUrl()) { this }
