package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.input.DesignTextField
import com.mena97villalobos.designsystem.input.FormField
import com.mena97villalobos.designsystem.overlay.LocalOverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHostContent
import com.mena97villalobos.designsystem.overlay.inertBehindOverlays
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.ExportedImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val DISCLAIMER =
    "Sending art uses Samsung's undocumented local API. It works on a 2026 Frame (art API 6.0.0.0) and, by the " +
        "open-source samsungtvws project, on 2024-2025 Frames; a TV update could change it. The first time, press " +
        "Allow on the TV when it asks."

private const val DEVELOPER_TOGGLE_HELP =
    "Debug builds only. Uses ws:// and http:// instead of the TV's TLS port, for the fake TV on the computer " +
        "(10.0.2.2 from the emulator)."

private const val PAIRING_HINT = "Press Allow on your TV now. It waits about 30 seconds."

/** Find and pair the Frame, then upload [image] to art mode and show it. */
@Composable
fun TvScreen(image: ExportedImage?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val controller = remember { TvController(createTvPlatform(), scope) }
    DisposableEffect(controller) {
        onDispose { CoroutineScope(Dispatchers.Default).launch { controller.close() } }
    }
    val state by controller.state.collectAsState()
    val access = rememberLocalNetworkAccess()
    // Debug builds never search on their own: on an emulator the search could leave through the host's network.
    // Release builds search on open only when local network access is already granted, so no prompt pops up unasked.
    LaunchedEffect(controller) { if (!state.developerOptionsAvailable && access.granted) controller.search() }
    val actions = remember(controller, access) { TvActions(controller, access) }
    val overlays = remember { OverlayHost() }
    CompositionLocalProvider(LocalOverlayHost provides overlays) {
        ScreenScaffold(
            modifier = modifier,
            keyboardAware = true,
            topBar = { TopBar(title = "Send to TV", navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .inertBehindOverlays(overlays)
                        .verticalScroll(rememberScrollState())
                        .padding(DesignSpace.s16),
                    verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
                ) {
                    TvScreenContent(image, state, controller, actions)
                }
                OverlayHostContent(overlays)
            }
        }
    }
}

@Composable
private fun TvScreenContent(image: ExportedImage?, state: TvUiState, controller: TvController, actions: TvActions) {
    InfoBanner(tone = StatusTone.Info, icon = DesignIcons.Info, text = DISCLAIMER)
    val connected = state.connection as? ConnectionState.Connected
    if (connected == null) {
        FindTvSection(state, controller, actions)
    } else {
        ConnectedSection(connected)
    }
    ConnectionStatus(state.connection)
    if (image != null && connected != null) SendSection(image, state.send, controller)
    if (image != null && connected == null) ImagePreview(image)
    if (connected != null) ConnectedLibrary(controller)
    ForgetButton(state, controller)
}

/** The sections that need a connected TV: send several, the pictures on it, and its slideshow. */
@Composable
private fun ConnectedLibrary(controller: TvController) {
    val library by controller.library.state.collectAsState()
    val slideshow by controller.slideshow.state.collectAsState()
    val batch by controller.batch.state.collectAsState()
    var overlay by remember { mutableStateOf(LibraryOverlay()) }
    BatchSendSection(batch, controller.batch)
    LibrarySection(library, controller.library, overlay) { overlay = it }
    SlideshowSection(slideshow, controller.slideshow)
}

@Composable
private fun FindTvSection(state: TvUiState, controller: TvController, actions: TvActions) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        val busy = state.connection is ConnectionState.Reaching || state.connection is ConnectionState.Pairing
        SectionLabel("TVs on this network")
        SectionCard {
            Column {
                when (val discovery = state.discovery) {
                    DiscoveryState.Idle -> SectionBlurb(
                        "Tap Search to look for Samsung TVs on this Wi-Fi, or enter the TV's address below.",
                        Modifier.padding(DesignSpace.s16),
                    )

                    DiscoveryState.Searching -> SearchingRow()

                    is DiscoveryState.Failed -> SectionBlurb(discovery.message, Modifier.padding(DesignSpace.s16))

                    is DiscoveryState.Done ->
                        DiscoveredList(discovery.tvs, enabled = !busy, onPick = actions::connect)
                }
            }
        }
        OutlineButton(
            text = if (state.discovery == DiscoveryState.Idle) "Search" else "Search again",
            onClick = actions::search,
            enabled = state.discovery != DiscoveryState.Searching,
            modifier = Modifier.fillMaxWidth(),
        )
        FormField(
            label = "TV address",
            helper = "The IP address shown on the TV under Settings > Connection > Network > Network status.",
        ) {
            DesignTextField(
                value = state.hostInput,
                onValueChange = controller::onHostInput,
                textStyle = sansStyle(DesignTypeScale.body),
                placeholder = "192.168.1.20",
                keyboardType = KeyboardType.Uri,
                autoCorrect = false,
                imeAction = ImeAction.Go,
                keyboardActions = KeyboardActions(onGo = { actions.connect(state.hostInput) }),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.developerOptionsAvailable) {
            SettingsGroup {
                SettingsSwitchRow(
                    title = "Developer: plain connection (fake TV)",
                    support = DEVELOPER_TOGGLE_HELP,
                    checked = state.plainConnection,
                    onCheckedChange = controller::onPlainConnection,
                )
            }
        }
        SolidButton(
            text = "Connect",
            onClick = { actions.connect(state.hostInput) },
            enabled = !busy && state.hostInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Search and connect, each behind the local network permission. */
private class TvActions(private val controller: TvController, private val access: LocalNetworkAccess) {
    fun search() = access.runWithAccess(onDenied = { controller.onLocalNetworkDenied() }) { controller.search() }

    fun connect(host: String) =
        access.runWithAccess(onDenied = { controller.onLocalNetworkDenied(host) }) { controller.connect(host) }
}

@Composable
private fun SearchingRow() {
    Row(
        modifier = Modifier.padding(DesignSpace.s16),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingSpinner(contentDescription = null)
        SectionBlurb("Looking for Samsung TVs...")
    }
}

@Composable
private fun DiscoveredList(tvs: List<DiscoveredTv>, enabled: Boolean, onPick: (String) -> Unit) {
    if (tvs.isEmpty()) {
        SectionBlurb(
            "No Samsung TV answered. Check that the TV is on and on the same Wi-Fi, or enter its address below.",
            Modifier.padding(DesignSpace.s16),
        )
        return
    }
    // Rows pad themselves by DesignSpace.s4, so this inset puts their text 16dp in, in line with the card's blurbs.
    Column(Modifier.padding(horizontal = DesignSpace.s12, vertical = DesignSpace.s4)) {
        tvs.forEachIndexed { index, tv ->
            if (index > 0) RowDivider()
            DiscoveredRow(tv, enabled, onPick)
        }
    }
}

@Composable
private fun DiscoveredRow(tv: DiscoveredTv, enabled: Boolean, onPick: (String) -> Unit) {
    val info = tv.info
    val support = when {
        info == null -> "${tv.host} - did not answer device info"
        info.frameTvSupport -> "${tv.host} - The Frame, ${info.modelName ?: info.model ?: "unknown model"}"
        else -> "${tv.host} - not a Frame (no art mode)"
    }
    ListRow(
        title = info?.name ?: "Samsung TV",
        support = support,
        onClick = { onPick(tv.host) },
        onClickLabel = "Connect",
        enabled = enabled,
    )
}

@Composable
private fun ConnectionStatus(connection: ConnectionState) {
    when (connection) {
        is ConnectionState.Reaching -> Waiting("Reaching the TV at ${connection.host}...")

        is ConnectionState.Pairing -> if (connection.needsAllow) {
            InfoBanner(
                tone = StatusTone.Warn,
                icon = DesignIcons.Warning,
                title = "Waiting for the TV",
                text = PAIRING_HINT,
            )
        } else {
            Waiting("Pairing with the TV...")
        }

        is ConnectionState.Failed -> InfoBanner(
            tone = StatusTone.Danger,
            icon = DesignIcons.Warning,
            title = "Could not connect",
            text = connection.message,
        )

        is ConnectionState.Connected, ConnectionState.Disconnected -> Unit
    }
}

@Composable
internal fun Waiting(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingSpinner(contentDescription = null)
        SectionBlurb(text)
    }
}

@Composable
private fun ForgetButton(state: TvUiState, controller: TvController) {
    val known = state.connection !is ConnectionState.Disconnected || state.hostInput.isNotBlank()
    if (!known) return
    val danger = LocalDesignColors.current.Danger
    OutlineButton(
        text = "Forget this TV",
        onClick = controller::forget,
        borderColor = danger,
        textColor = danger,
        modifier = Modifier.fillMaxWidth(),
    )
}
