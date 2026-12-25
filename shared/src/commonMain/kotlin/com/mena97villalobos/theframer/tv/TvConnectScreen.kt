package com.mena97villalobos.theframer.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.input.DesignTextField
import com.mena97villalobos.designsystem.input.FormField
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignMotion
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.screenGutter

private const val PLAIN_CONNECTION_HELP =
    "Debug builds only: talks to the fake TV on the computer (10.0.2.2 from the emulator) without TLS."

/** Finds a TV and pairs with it: by searching, or by its address. [onConnect] gets the name of the connected TV. */
@Composable
internal fun ConnectScreen(
    state: TvUiState,
    finder: TvFinder,
    actions: TvActions,
    onConnect: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val found by finder.state.collectAsState()
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    // Kept here and not with the field, which goes while the app is connecting: after a failed or cancelled try the
    // address is still there to be corrected.
    var addressOpen by rememberSaveable { mutableStateOf(false) }
    val connect: (String) -> Unit = { host ->
        asked = host
        actions.connect(host)
    }
    LaunchedEffect(finder, actions) {
        if (actions.searchesAlone && found.discovery == DiscoveryState.Idle) actions.search()
    }
    val leave by rememberUpdatedState(onConnect)
    LaunchedEffect(state.connection, asked) {
        // The TV before this one may still be connected for a moment.
        val connected = (state.connection as? ConnectionState.Connected)?.takeIf { it.tv.host == asked }
        if (connected != null) leave(connected.tv.displayName)
    }
    val connecting = state.connection as? ConnectionState.Connecting
    ScreenScaffold(
        modifier = modifier,
        keyboardAware = true,
        topBar = { TopBar("Connect your TV", navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
    ) {
        when {
            connecting == null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = screenGutter, vertical = DesignSpace.s16),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
            ) {
                ConnectForm(state, found.discovery, actions, connect, failed = asked != null)
                AddressEntry(
                    state = state,
                    address = found.hostInput,
                    finder = finder,
                    actions = actions,
                    onPick = connect,
                    open = addressOpen,
                    onToggle = { addressOpen = !addressOpen },
                )
            }

            connecting.needsAllow -> AllowPrompt(actions::cancel)

            else -> WaitingForTv("Connecting to the TV", line = null, onCancel = actions::cancel)
        }
    }
}

@Composable
private fun ColumnScope.ConnectForm(
    state: TvUiState,
    discovery: DiscoveryState,
    actions: TvActions,
    onPick: (String) -> Unit,
    failed: Boolean,
) {
    SectionBlurb("Turn on the TV and keep the phone on the same Wi-Fi.")
    (state.connection as? ConnectionState.Failed)?.takeIf { failed }?.let {
        InfoBanner(StatusTone.Danger, DesignIcons.Warning, it.message, liveRegion = LiveRegionMode.Polite)
    }
    if (!actions.granted) {
        SectionBlurb("Android will ask to let TheFramer find devices on your network.", subdued = true)
    }
    when (discovery) {
        DiscoveryState.Idle -> SolidButton("Find my TV", actions::search, Modifier.fillMaxWidth())

        DiscoveryState.Searching -> SearchingRow()

        is DiscoveryState.Failed -> EmptyState(
            title = "The search did not work",
            body = discovery.message,
            primaryLabel = "Search again",
            onPrimary = actions::search,
        )

        is DiscoveryState.Done -> if (discovery.tvs.isEmpty()) {
            EmptyState(
                title = "No TV found",
                body = "Check that it is on and on the same Wi-Fi.",
                primaryLabel = "Search again",
                onPrimary = actions::search,
            )
        } else {
            FoundTvs(discovery.tvs, knownKey = state.last?.tvKey, onPick)
            OutlineButton("Search again", actions::search, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SearchingRow() {
    Row(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingSpinner(contentDescription = null)
        SectionBlurb("Looking for TVs")
    }
}

@Composable
private fun FoundTvs(tvs: List<DiscoveredTv>, knownKey: String?, onPick: (String) -> Unit) {
    SectionCard {
        // Rows pad themselves by DesignSpace.s4, so this inset puts their text 16dp in.
        Column(Modifier.padding(horizontal = DesignSpace.s12, vertical = DesignSpace.s4)) {
            tvs.forEachIndexed { index, tv ->
                if (index > 0) RowDivider()
                val info = tv.info
                val isFrame = info?.frameTvSupport == true
                ListRow(
                    title = info?.name ?: "Samsung TV",
                    support = when {
                        info == null -> "Did not say what it is"
                        !isFrame -> "Not a Frame TV"
                        info.id == knownKey -> "Your TV"
                        else -> info.modelName ?: "The Frame"
                    },
                    onClick = { onPick(tv.host) },
                    onClickLabel = "Connect",
                    // One that did not answer may still be a Frame, so it can be tried.
                    enabled = info == null || isFrame,
                    leading = { Glyph(FramerIcons.Tv, contentDescription = null) },
                )
            }
        }
    }
}

/** For the TVs a search does not find; closed until asked for, because the search finds nearly all. */
@Composable
private fun AddressEntry(
    state: TvUiState,
    address: String,
    finder: TvFinder,
    actions: TvActions,
    onPick: (String) -> Unit,
    open: Boolean,
    onToggle: () -> Unit,
) {
    ListRow(
        title = "Enter the address instead",
        modifier = Modifier.semantics { stateDescription = if (open) "Open" else "Closed" },
        onClick = onToggle,
        onClickLabel = if (open) "Close" else "Open",
        trailing = {
            Glyph(
                icon = if (open) DesignIcons.ChevronUp else DesignIcons.ChevronDown,
                contentDescription = null,
                size = DesignIconSize.inline,
            )
        },
    )
    AnimatedVisibility(
        visible = open,
        enter = fadeIn(DesignMotion.enter()) + expandVertically(DesignMotion.enter()),
        exit = fadeOut(DesignMotion.exit()) + shrinkVertically(DesignMotion.exit()),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
            FormField(label = "TV address", helper = "On the TV: Settings, Connection, Network, Network status.") {
                DesignTextField(
                    value = address,
                    onValueChange = finder::onHostInput,
                    textStyle = sansStyle(DesignTypeScale.body),
                    placeholder = "192.168.1.20",
                    keyboardType = KeyboardType.Uri,
                    autoCorrect = false,
                    imeAction = ImeAction.Go,
                    keyboardActions = KeyboardActions(onGo = { if (address.isNotBlank()) onPick(address) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.developerOptionsAvailable) {
                SettingsGroup {
                    SettingsSwitchRow(
                        title = "Plain connection (fake TV)",
                        support = PLAIN_CONNECTION_HELP,
                        checked = state.plainConnection,
                        onCheckedChange = actions::usePlainConnection,
                    )
                }
            }
            SolidButton("Connect", { onPick(address) }, Modifier.fillMaxWidth(), enabled = address.isNotBlank())
        }
    }
}
