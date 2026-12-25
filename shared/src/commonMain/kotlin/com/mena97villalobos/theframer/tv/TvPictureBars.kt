package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.overlay.ModalDialog
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.screenGutter

/** The bar under the grid while nothing is selected. */
@Composable
internal fun AddPicturesBar(connected: Boolean, onAdd: () -> Unit) {
    SolidButton(
        text = "Add pictures",
        onClick = onAdd,
        enabled = connected,
        modifier = Modifier.fillMaxWidth().padding(horizontal = screenGutter, vertical = DesignSpace.s12),
    )
}

/** The bar under the grid for the selected pictures. It is pinned, so the tiles never move when a selection starts. */
@Composable
internal fun SelectionBar(state: TvLibraryState, connected: Boolean, library: TvLibraryController) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val enabled = connected && !state.busy
    val danger = LocalDesignColors.current.Danger
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = screenGutter, vertical = DesignSpace.s8),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "${state.selected.size} selected",
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = sansStyle(DesignTypeScale.body, FontWeight.Medium),
            )
            TextActionButton("Clear", library::clearSelection)
        }
        ButtonPair(
            firstLabel = "Add to slideshow",
            secondLabel = "Delete",
            first = { label, sized ->
                OutlineButton(
                    text = label,
                    onClick = { library.setInSlideshow(state.selected, inSlideshow = true) },
                    modifier = sized,
                    enabled = enabled,
                    contentPadX = DesignSpace.s12,
                )
            },
            second = { label, sized ->
                OutlineButton(
                    text = label,
                    onClick = { confirming = true },
                    modifier = sized,
                    enabled = enabled,
                    borderColor = danger,
                    textColor = danger,
                    contentPadX = DesignSpace.s12,
                )
            },
        )
    }
    if (confirming) {
        DeleteDialog(
            what = pictureCount(state.selected.size),
            onConfirm = {
                confirming = false
                library.delete(state.selected)
            },
            onDismiss = { confirming = false },
        )
    }
}

/** Asks before [what] goes from the TV. */
@Composable
internal fun DeleteDialog(what: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ModalDialog(
        title = "Delete $what from the TV?",
        body = "This cannot be undone. This phone keeps only the last pictures you sent.",
        confirmLabel = "Delete",
        dismissLabel = "Keep",
        destructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
