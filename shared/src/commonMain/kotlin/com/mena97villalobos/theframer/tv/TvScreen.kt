package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.fit.rememberPhotoPicker
import com.mena97villalobos.theframer.kit.Toasts
import com.mena97villalobos.theframer.kit.screenGutter

/**
 * What is on the TV and its slideshow, or finding and pairing a TV when none was. [controller] is the app's one
 * connection: it stays open when this screen goes, and so does whatever it is sending. A photo picked here goes to
 * [onPickPhoto], to be fitted first.
 */
@Composable
internal fun TvScreen(
    controller: TvController,
    toasts: Toasts,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPickPhoto: (ImageSource) -> Unit = {},
    onOpenGallery: () -> Unit = {},
) {
    // Before anything that comes and goes. A picker that went with its sheet, or with the layout of a phone that was
    // turned meanwhile, would hand the chosen photo to nobody.
    val ways = NewPictureWays(rememberPhotoPicker(onPickPhoto), onOpenGallery)
    val state by controller.state.collectAsState()
    val access = rememberLocalNetworkAccess()
    val actions = remember(controller, access) { TvActions(controller, access) }
    // Whoever came to connect their first TV came from somewhere, and goes back there once it is connected.
    val firstTv = rememberSaveable { state.last == null }
    var finding by rememberSaveable { mutableStateOf(firstTv) }
    val leaveSearch = { if (firstTv || state.last == null) onBack() else finding = false }
    PlatformBackHandler(enabled = finding, onBack = leaveSearch)
    val connected = state.connection is ConnectionState.Connected
    LaunchedEffect(controller) {
        controller.batch.loadExports()
        controller.connectToLast(ConnectMode.Quiet)
    }
    // Read here and not at every connect, so that a picture sent from another screen does not wait for thumbnails.
    LaunchedEffect(controller, connected) {
        if (connected) {
            controller.library.refresh()
            controller.slideshow.load()
        }
    }
    if (state.last == null || finding) {
        ConnectScreen(
            state = state,
            finder = controller.finder,
            actions = actions,
            onConnect = { name ->
                toasts.show("Connected to $name")
                finding = false
                if (firstTv) onBack()
            },
            onBack = leaveSearch,
            modifier = modifier,
        )
    } else {
        TvPicturesScreen(
            state = state,
            controller = controller,
            toasts = toasts,
            actions = actions,
            ways = ways,
            onFindAnother = {
                controller.finder.reset()
                finding = true
            },
            onBack = onBack,
            modifier = modifier,
        )
    }
}

/** What reaches the network, each behind the phone's permission for it. */
internal class TvActions(private val controller: TvController, private val access: LocalNetworkAccess) {
    /** Whether a search can start without Android asking the user something first. */
    val granted: Boolean get() = access.granted

    /** Whether the app may search as soon as the screen opens: never in a debug build, which may be on an emulator. */
    val searchesAlone: Boolean get() = granted && !controller.state.value.developerOptionsAvailable

    fun search() = access.runWithAccess(onDenied = controller.finder::onLocalNetworkDenied, controller.finder::search)

    fun connect(host: String) =
        access.runWithAccess(onDenied = controller.finder::onLocalNetworkDenied) { controller.connect(host) }

    /** Connects to the TV used last, because the user asked for it. */
    fun reconnect() = access.runWithAccess(onDenied = controller::onLocalNetworkDenied) {
        controller.connectToLast(ConnectMode.Asked)
    }

    fun cancel() = controller.cancelConnect()

    fun usePlainConnection(enabled: Boolean) = controller.onPlainConnection(enabled)
}

/** Whether the window is wider than it is high: a phone on its side, where a bar at the bottom costs too much. */
internal val wideWindow: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalWindowInfo.current.containerSize.let { it.width > it.height }

private const val SHEET_HEIGHT = 0.86f

/** How much of the window's height a sheet may take: all of it on a phone on its side, which has little to give. */
internal val sheetHeight: Float
    @Composable @ReadOnlyComposable
    get() = if (wideWindow) 1f else SHEET_HEIGHT

/** Fills the screen while the TV waits for somebody to press Allow on it. */
@Composable
internal fun AllowPrompt(onCancel: () -> Unit, modifier: Modifier = Modifier) {
    WaitingForTv(
        title = "Press Allow on the TV",
        line = "It waits about 30 seconds.",
        onCancel = onCancel,
        modifier = modifier,
    )
}

/** Fills the screen while the app is reaching the TV: [title], a [line] when there is more to say, and a way out. */
@Composable
internal fun WaitingForTv(title: String, line: String?, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = screenGutter, vertical = DesignSpace.s24),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            BasicText(
                text = title,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
            )
            line?.let { SectionBlurb(it) }
            LoadingSpinner(contentDescription = null, size = DesignIconSize.bar)
            TextActionButton(text = "Cancel", onClick = onCancel, modifier = Modifier.align(Alignment.End))
        }
    }
}

/** A result line in the tone the controller gave it, announced when it appears. */
@Composable
internal fun NoticeBanner(notice: TvNotice, modifier: Modifier = Modifier) {
    val (tone, icon) = when (notice.tone) {
        NoticeTone.Done -> StatusTone.Ok to DesignIcons.Check
        NoticeTone.Unsure -> StatusTone.Info to DesignIcons.Info
        NoticeTone.Failed -> StatusTone.Danger to DesignIcons.Warning
    }
    InfoBanner(tone, icon, notice.message, modifier, liveRegion = LiveRegionMode.Polite)
}

/** Says a [notice] of something done as a toast and clears it; the other tones stay on screen until the next action. */
@Composable
internal fun ToastWhenDone(notice: TvNotice?, toasts: Toasts, onSay: () -> Unit) {
    val say by rememberUpdatedState(onSay)
    LaunchedEffect(notice) {
        if (notice?.tone == NoticeTone.Done) {
            toasts.show(notice.message)
            say()
        }
    }
}
