package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.min
import com.mena97villalobos.designsystem.button.CircleIconButton
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.fit.rememberPhotoPicker
import com.mena97villalobos.theframer.gallery.ArtSource
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.GalleryKind
import com.mena97villalobos.theframer.gallery.shownTitle
import com.mena97villalobos.theframer.gallery.themesFor
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.landscape
import com.mena97villalobos.theframer.kit.screenGutter
import com.mena97villalobos.theframer.kit.sideInsets
import com.mena97villalobos.theframer.send.SendController
import com.mena97villalobos.theframer.send.closedSendLine

/** How much of a landscape window's height the picture may take, so that its buttons fit above the gesture bar. */
private const val LANDSCAPE_PICTURE_HEIGHT = 0.42f
private const val LANDSCAPE_PICTURE_PANE = 0.46f

/** The rail shows the newest of the saved ones; the others are behind "See all". */
private const val SAVED_ON_HOME = 12

/**
 * A picture worth hanging, one tap from the TV, and the ways to another one. [pictures] is what the picture of the day
 * is chosen from.
 */
@Composable
internal fun HomeScreen(
    services: AppServices,
    navigator: Navigator,
    onSend: (Artwork) -> Unit,
    modifier: Modifier = Modifier,
    pictures: List<Artwork> = paintingsInTheApp,
) {
    val today = rememberDayPicture(pictures)
    // Above the two layouts: turning the phone inside the picker swaps them, and a picker that went with its layout
    // would hand the chosen photo to nobody.
    val pickPhoto = rememberPhotoPicker { navigator.push(Route.Fit(it)) }
    val onSettings = { navigator.push(Route.Settings) }
    if (landscape) {
        ScreenScaffold(modifier = modifier) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(sideInsets).windowInsetsPadding(WindowInsets.statusBars)) {
                BoxWithConstraints(Modifier.weight(LANDSCAPE_PICTURE_PANE).fillMaxHeight()) {
                    val pictureWidth = min(maxWidth - screenGutter, maxHeight * LANDSCAPE_PICTURE_HEIGHT * PANEL_ASPECT)
                    ScrollingPane {
                        SendingBanner(services.send, Modifier.padding(start = screenGutter))
                        today.artwork?.let { artwork ->
                            DayPictureCard(
                                artwork = artwork,
                                actions = artwork.actions(navigator, onSend),
                                onShowAnother = today.onShowAnother,
                                modifier = Modifier.padding(start = screenGutter),
                                pictureModifier = Modifier
                                    .width(pictureWidth)
                                    .clip(RoundedCornerShape(LocalDesignMetrics.current.radiusCard)),
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f - LANDSCAPE_PICTURE_PANE).fillMaxHeight()) {
                    HomeBar(onSettings)
                    ScrollingPane { HomeWays(services, navigator, pickPhoto) }
                }
            }
        }
    } else {
        ScreenScaffold(modifier = modifier, topBar = { HomeBar(onSettings) }) {
            ScrollingPane {
                SendingBanner(services.send, Modifier.padding(horizontal = screenGutter))
                today.artwork?.let { artwork ->
                    DayPictureCard(
                        artwork = artwork,
                        actions = artwork.actions(navigator, onSend),
                        onShowAnother = today.onShowAnother,
                        textModifier = Modifier.padding(horizontal = screenGutter),
                    )
                }
                HomeWays(services, navigator, pickPhoto)
            }
        }
    }
}

private fun Artwork.actions(navigator: Navigator, onSend: (Artwork) -> Unit) = DayPictureActions(
    onOpen = { navigator.push(Route.Detail(this)) },
    onSend = { onSend(this) },
    onAdjust = { navigator.push(toEditor()) },
)

@Composable
private fun HomeBar(onSettings: () -> Unit) {
    TopBar(title = "TheFramer", actions = { CircleIconButton(DesignIcons.Settings, "Settings", onSettings) })
}

@Composable
private fun ScrollingPane(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Inside the scroll: the list runs under the gesture bar while scrolling and ends above it.
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = DesignSpace.s24),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s20),
    ) { content() }
}

/** A send that goes on behind its closed sheet; tapping opens the sheet again. */
@Composable
private fun SendingBanner(send: SendController, modifier: Modifier = Modifier) {
    val progress by send.progress.collectAsState()
    val line = closedSendLine(progress) ?: return
    InfoBanner(
        tone = StatusTone.Info,
        icon = FramerIcons.Tv,
        text = line,
        modifier = modifier,
        actionLabel = "Open",
        onAction = send::open,
        leading = if (progress?.running == true) ({ LoadingSpinner(contentDescription = null) }) else null,
    )
}

/** Everything under the picture of the day: the TV, the ways to another picture, and the ones already here. */
@Composable
private fun HomeWays(services: AppServices, navigator: Navigator, onPickPhoto: () -> Unit) {
    val recent by services.exports.exports.collectAsState()
    val saved by services.saved.saved.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s20)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
            SettingsGroup(Modifier.padding(horizontal = screenGutter)) {
                TvRow(services.tv, onOpen = { navigator.push(Route.Tv) })
                RowDivider()
                SettingsRow("Choose a photo", support = "From this phone", onClick = onPickPhoto, onClickLabel = "Open")
                RowDivider()
                SettingsRow(
                    title = "Browse the gallery",
                    support = "Free-to-use art from museums and NASA",
                    onClick = { navigator.push(Route.Gallery()) },
                    onClickLabel = "Open",
                )
            }
            // Every kind has a source that is always there. Asking which ones are would make the first screen of a cold
            // start wait for their HTTP clients.
            val subjects = remember { themesFor(GalleryKind.Paintings, ArtSource.entries) }
            SubjectRow(subjects, onOpen = { navigator.push(Route.Gallery(it.start)) })
        }
        if (recent.isNotEmpty()) {
            val items = remember(recent) {
                recent.map { export ->
                    RailItem(export.path, export.displayTitle(), export.support(), export.fileUrl()) {
                        navigator.push(Route.Kept(export))
                    }
                }
            }
            PictureRail("Recent", items)
        }
        if (saved.isNotEmpty()) {
            val items = remember(saved) {
                saved.take(SAVED_ON_HOME).map { artwork ->
                    RailItem(artwork.key, artwork.shownTitle, artwork.artist, artwork.thumbnailUrl) {
                        navigator.push(Route.Detail(artwork))
                    }
                }
            }
            PictureRail("Saved", items, onSeeAll = { navigator.push(Route.Saved) })
        }
    }
}
