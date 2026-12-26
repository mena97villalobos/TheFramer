package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.data.FactList
import com.mena97villalobos.designsystem.overlay.ModalDialog
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.SheetHeader

/** How sending works, here and in the settings. */
internal const val SENDING_EXPLAINED =
    "Pictures go straight from this phone to the TV over your Wi-Fi. Samsung does not publish how art mode works, so " +
        "a TV update could stop this. It has worked on a 2026 Frame."

/** The facts about the TV, how sending works, and the way to forget it. */
@Composable
internal fun TvDetailsSheet(state: TvUiState, controller: TvController, onClose: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val name = state.last?.displayName ?: UNNAMED_TV
    val connected = state.connection is ConnectionState.Connected
    val danger = LocalDesignColors.current.Danger
    val look by controller.look.state.collectAsState()
    val artMode by controller.artMode.state.collectAsState()
    val library by controller.library.state.collectAsState()
    val facts = @Composable { TvFacts(state, name, artMode.isOn, library.freeBytes) }
    LaunchedEffect(controller) {
        // The TV turns art mode on and off without telling.
        controller.artMode.load()
        controller.look.load()
    }
    val forget: @Composable () -> Unit = {
        OutlineButton(
            text = "Forget this TV",
            onClick = { confirming = true },
            borderColor = danger,
            textColor = danger,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    BottomSheet(
        onDismiss = onClose,
        heightFraction = sheetHeight,
        wrapContent = true,
        scrollable = true,
        paneTitle = "TV details",
    ) {
        if (wideWindow) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(DesignSpace.s12)) {
                SheetHeader(title = "TV details", onClose = onClose)
                Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s24)) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(DesignSpace.s16)) {
                        facts()
                        forget()
                    }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(DesignSpace.s12)) {
                        LookSection(look, controller.look, enabled = connected)
                        HowItWorks()
                    }
                }
            }
        } else {
            Column(Modifier.padding(bottom = DesignSpace.s24), Arrangement.spacedBy(DesignSpace.s16)) {
                SheetHeader(title = "TV details", onClose = onClose)
                facts()
                LookSection(look, controller.look, enabled = connected)
                HowItWorks()
                forget()
            }
        }
    }
    if (confirming) {
        ModalDialog(
            title = "Forget $name?",
            body = "You will need to press Allow on the TV again. Pictures on the TV stay there.",
            confirmLabel = "Forget",
            dismissLabel = "Keep",
            destructive = true,
            onConfirm = {
                onClose()
                controller.forget()
            },
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun TvFacts(state: TvUiState, name: String, artModeOn: Boolean?, freeBytes: Long?) {
    val connected = state.connection as? ConnectionState.Connected
    FactList(Modifier.fillMaxWidth()) {
        Fact("Name", name)
        state.last?.host?.let { Fact("Address", it, mono = true) }
        if (connected == null) {
            Fact("Connection", "Not connected")
        } else {
            Fact("Model", connected.info.modelName ?: connected.info.model ?: "Not reported")
            Fact("Art mode", artModeOn?.let { if (it) "On" else "Off" } ?: "Not reported")
            freeBytes?.let { Fact("Free for pictures", sizeLabel(it)) }
            Fact("Art API", connected.apiVersion ?: "Not reported", mono = connected.apiVersion != null)
        }
    }
}

@Composable
private fun HowItWorks(modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(DesignSpace.s12)) {
        SectionLabel("How sending works")
        SectionBlurb(SENDING_EXPLAINED)
    }
}
