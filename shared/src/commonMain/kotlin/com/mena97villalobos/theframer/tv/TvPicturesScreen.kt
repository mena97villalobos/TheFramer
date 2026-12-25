package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import com.mena97villalobos.designsystem.button.CircleIconButton
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.overlay.Menu
import com.mena97villalobos.designsystem.overlay.MenuItem
import com.mena97villalobos.designsystem.overlay.menuAnchor
import com.mena97villalobos.designsystem.overlay.rememberMenuAnchor
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Toasts
import com.mena97villalobos.theframer.kit.screenGutter

/** The two parts of the TV's screen. */
internal enum class TvPart { Pictures, Slideshow }

private val PARTS = listOf(Segment(TvPart.Pictures, "Pictures"), Segment(TvPart.Slideshow, "Slideshow"))

/** Which sheet is open over the TV's screen. */
internal enum class TvSheet { None, AddPictures, Details }

/** The TV's own screen: the pictures on it, its slideshow, and a way back when it is not connected. */
@Composable
internal fun TvPicturesScreen(
    state: TvUiState,
    controller: TvController,
    toasts: Toasts,
    actions: TvActions,
    ways: NewPictureWays,
    onFindAnother: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val library by controller.library.state.collectAsState()
    val slideshow by controller.slideshow.state.collectAsState()
    val batch by controller.batch.state.collectAsState()
    var part by rememberSaveable { mutableStateOf(TvPart.Pictures) }
    var sheet by rememberSaveable { mutableStateOf(TvSheet.None) }
    val name = state.last?.displayName ?: UNNAMED_TV
    val connected = state.connection is ConnectionState.Connected
    // What was read once stays on screen through a dropped connection.
    val shown = library.listing.isAnswer
    val wide = wideWindow
    // In the top bar of a phone on its side, where a row of its own would cost the grid a third of its height.
    val parts: @Composable (Modifier) -> Unit = { SegmentedPicker(PARTS, part, { part = it }, it, fillsWidth = !wide) }
    ToastWhenDone(library.notice, toasts, controller.library::clearNotice)
    ToastWhenDone(slideshow.notice, toasts, controller.slideshow::clearNotice)
    ToastWhenDone(batch.notice, toasts) {
        controller.batch.clearNotice()
        if (sheet == TvSheet.AddPictures) sheet = TvSheet.None
    }
    ScreenScaffold(
        modifier = modifier,
        topBar = {
            TopBar(
                title = name,
                navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
                actions = {
                    if (wide && shown) {
                        parts(Modifier)
                        if (part == TvPart.Pictures) AddPicturesIcon(connected) { sheet = TvSheet.AddPictures }
                    }
                    MoreMenu(connected, controller, onDetails = { sheet = TvSheet.Details })
                },
            )
        },
        bottomBar = tvBar(part, library, slideshow, controller, connected) { sheet = TvSheet.AddPictures },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            if (shown) {
                ConnectionBanner(state.connection, name, actions)
                if (sheet != TvSheet.AddPictures) BatchBanner(batch, onOpen = { sheet = TvSheet.AddPictures })
                if (!wide) {
                    parts(Modifier.fillMaxWidth().padding(horizontal = screenGutter).padding(bottom = DesignSpace.s8))
                }
                TvPartContent(
                    part = part,
                    library = library,
                    slideshow = slideshow,
                    controller = controller,
                    connected = connected,
                    onAdd = { sheet = TvSheet.AddPictures },
                )
            } else {
                NotShown(state.connection, name, actions, onFindAnother)
            }
        }
    }
    val closeSheet = { sheet = TvSheet.None }
    when (sheet) {
        TvSheet.None -> Unit
        TvSheet.AddPictures -> AddPicturesSheet(batch, controller.batch, library.exportsOnTv, ways, closeSheet)
        TvSheet.Details -> TvDetailsSheet(state, controller, closeSheet)
    }
}

/** Whether the TV answered with its pictures, or with a list that cannot be read: its slideshow works without one. */
private val LibraryListing.isAnswer: Boolean get() = this is LibraryListing.Loaded || this is LibraryListing.Failed

/** The bar for what is on screen; null where there is nothing to do, or no room for one on a phone on its side. */
@Composable
private fun tvBar(
    part: TvPart,
    library: TvLibraryState,
    slideshow: TvSlideshowState,
    controller: TvController,
    connected: Boolean,
    onAdd: () -> Unit,
): (@Composable ColumnScope.() -> Unit)? {
    val selecting = part == TvPart.Pictures && library.selected.isNotEmpty()
    return when {
        !library.listing.isAnswer || (wideWindow && !selecting) -> null

        selecting -> ({ SelectionBar(library, connected, controller.library) })

        part == TvPart.Slideshow -> ({ ApplyBar(slideshow, connected, controller.slideshow) })

        // The empty grid has the same button in its middle.
        library.loaded?.pictures?.isEmpty() == true -> null

        else -> ({ AddPicturesBar(connected, onAdd) })
    }
}

@Composable
private fun ColumnScope.TvPartContent(
    part: TvPart,
    library: TvLibraryState,
    slideshow: TvSlideshowState,
    controller: TvController,
    connected: Boolean,
    onAdd: () -> Unit,
) {
    val fill = Modifier.weight(1f).fillMaxWidth()
    val failed = library.listing as? LibraryListing.Failed
    when {
        part == TvPart.Slideshow -> SlideshowForm(slideshow, controller.slideshow, connected, fill)

        failed != null -> WayOut(
            title = "Could not read the pictures on the TV",
            body = failed.message,
            action = "Try again",
            onAction = controller.library::refresh,
            modifier = fill,
        )

        else -> TvPictureGrid(library, controller.library, connected, onAdd, fill)
    }
}

/** Add pictures on a phone on its side, where there is no bar for it. */
@Composable
private fun AddPicturesIcon(connected: Boolean, onAdd: () -> Unit) {
    CircleIconButton(DesignIcons.Plus, "Add pictures", onAdd, enabled = connected)
}

@Composable
private fun MoreMenu(connected: Boolean, controller: TvController, onDetails: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()
    val close = { open = false }
    CircleIconButton(
        icon = FramerIcons.More,
        contentDescription = "More",
        onClick = { open = true },
        modifier = Modifier.menuAnchor(anchor),
    )
    if (open) {
        Menu(anchor, onDismiss = close, paneTitle = "More") {
            MenuItem(
                text = "Refresh",
                enabled = connected,
                onClick = {
                    close()
                    controller.library.refresh()
                    controller.slideshow.load()
                },
            )
            MenuItem(
                text = "TV details",
                onClick = {
                    close()
                    onDetails()
                },
            )
        }
    }
}

/** Over what is still on screen: that the TV is not at the other end just now, and what to do about it. */
@Composable
private fun ConnectionBanner(connection: ConnectionState, name: String, actions: TvActions) {
    val modifier = Modifier.padding(horizontal = screenGutter).padding(bottom = DesignSpace.s12)
    when (connection) {
        is ConnectionState.Connected -> Unit

        is ConnectionState.Connecting -> InfoBanner(
            tone = StatusTone.Info,
            icon = DesignIcons.Info,
            text = if (connection.needsAllow) {
                "Press Allow on the TV. It waits about 30 seconds."
            } else {
                "Connecting to $name"
            },
            modifier = modifier,
            liveRegion = LiveRegionMode.Polite,
            leading = { LoadingSpinner(null) },
        )

        else -> InfoBanner(
            tone = StatusTone.Warn,
            icon = DesignIcons.Offline,
            text = when (connection) {
                is ConnectionState.Failed -> connection.message
                else -> "The connection dropped."
            },
            modifier = modifier,
            actionLabel = "Reconnect",
            onAction = actions::reconnect,
            liveRegion = LiveRegionMode.Polite,
        )
    }
}

/** A send of several pictures whose sheet was closed: how far it is, or why it stopped. */
@Composable
private fun BatchBanner(batch: TvBatchState, onOpen: () -> Unit) {
    val problem = batch.notice?.takeIf { it.tone != NoticeTone.Done }
    val text = batch.progress?.line ?: problem?.message ?: return
    InfoBanner(
        tone = if (problem?.tone == NoticeTone.Failed) StatusTone.Danger else StatusTone.Info,
        icon = if (problem?.tone == NoticeTone.Failed) DesignIcons.Warning else DesignIcons.Info,
        text = text,
        modifier = Modifier.padding(horizontal = screenGutter).padding(bottom = DesignSpace.s12),
        actionLabel = "Open",
        onAction = onOpen,
        liveRegion = LiveRegionMode.Polite,
        leading = if (batch.progress != null) ({ LoadingSpinner(null) }) else null,
    )
}

/** Instead of the pictures: what the app is waiting for, or why there are none and the way out. */
@Composable
private fun NotShown(
    connection: ConnectionState,
    name: String,
    actions: TvActions,
    onFindAnother: () -> Unit,
) {
    when (connection) {
        is ConnectionState.Connecting -> if (connection.needsAllow) {
            AllowPrompt(actions::cancel)
        } else {
            WaitingForTv("Connecting to $name", line = null, onCancel = actions::cancel)
        }

        is ConnectionState.Connected -> LoadingPictures()

        is ConnectionState.Failed -> FailedToConnect(connection, name, actions, onFindAnother)

        is ConnectionState.Dropped, ConnectionState.Disconnected -> WayOut(
            title = "$name is not connected",
            body = "Connect to see what is on it.",
            action = "Connect",
            onAction = actions::reconnect,
            onFindAnother = onFindAnother,
        )
    }
}

@Composable
private fun FailedToConnect(
    failed: ConnectionState.Failed,
    name: String,
    actions: TvActions,
    onFindAnother: () -> Unit,
) {
    val (title, body) = when (failed.problem) {
        ConnectProblem.NotFound -> "$name did not answer" to NOT_FOUND_HELP

        ConnectProblem.Moved ->
            "$name has another address now" to "Something else answers where it was. Look for the TV again."

        ConnectProblem.NotPaired ->
            "$name needs your OK again" to
                "It does not know this phone any more. Connect, then press Allow on the TV."

        ConnectProblem.Other -> "Could not connect to $name" to failed.message
    }
    WayOut(
        title = title,
        body = body,
        action = if (failed.problem == ConnectProblem.NotPaired) "Connect" else "Try again",
        onAction = actions::reconnect,
        onFindAnother = onFindAnother,
    )
}

@Composable
private fun WayOut(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    onFindAnother: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(horizontal = screenGutter, vertical = DesignSpace.s16),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
    ) {
        EmptyState(
            title = title,
            body = body,
            primaryLabel = action,
            onPrimary = onAction,
            secondaryLabel = onFindAnother?.let { "Look for another TV" },
            onSecondary = onFindAnother,
        )
    }
}
