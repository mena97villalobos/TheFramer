package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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

private const val HOW_IT_WORKS =
    "Samsung does not publish how art mode works, so a TV update could stop sending from working. It has worked on a " +
        "2026 Frame. Pictures go straight from this phone to the TV over your Wi-Fi."

/** The facts about the TV, how sending works, and the way to forget it. */
@Composable
internal fun TvDetailsSheet(state: TvUiState, controller: TvController, onClose: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val name = state.last?.displayName ?: UNNAMED_TV
    val connected = state.connection as? ConnectionState.Connected
    val danger = LocalDesignColors.current.Danger
    val look by controller.look.state.collectAsState()
    LaunchedEffect(controller) {
        // The TV turns art mode on and off without telling.
        controller.refreshArtMode()
        controller.look.load()
    }
    BottomSheet(onDismiss = onClose, wrapContent = true, scrollable = true, paneTitle = "TV details") {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = DesignSpace.s24),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            SheetHeader(title = "TV details", onClose = onClose)
            FactList(Modifier.fillMaxWidth()) {
                Fact("Name", name)
                state.last?.host?.let { Fact("Address", it, mono = true) }
                if (connected == null) {
                    Fact("Connection", "Not connected")
                } else {
                    Fact("Model", connected.info.modelName ?: connected.info.model ?: "Not reported")
                    Fact("Art mode", connected.artMode?.let { if (it == "on") "On" else "Off" } ?: "Not reported")
                    Fact("Art API", connected.apiVersion ?: "Not reported", mono = connected.apiVersion != null)
                }
            }
            LookSection(look, controller.look, enabled = connected != null)
            SectionLabel("How sending works")
            SectionBlurb(HOW_IT_WORKS)
            OutlineButton(
                text = "Forget this TV",
                onClick = { confirming = true },
                borderColor = danger,
                textColor = danger,
                modifier = Modifier.fillMaxWidth(),
            )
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
