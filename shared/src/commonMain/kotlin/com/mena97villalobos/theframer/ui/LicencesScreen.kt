package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.settings.SettingsScaffold
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.Licence
import com.mena97villalobos.theframer.core.appParts
import com.mena97villalobos.theframer.core.readLicence
import com.mena97villalobos.theframer.core.unwrapped
import com.mena97villalobos.theframer.kit.SheetHeader

/** What the app is made of, and the licences that came with it. */
@Composable
internal fun LicencesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var opened by rememberSaveable { mutableStateOf<Licence?>(null) }
    SettingsScaffold(
        eyebrow = "Settings",
        title = "Open-source licences",
        backLabel = "Back",
        onBack = onBack,
        modifier = modifier,
    ) {
        SectionBlurb(
            "TheFramer is open source under the Apache License 2.0. It is not made by Samsung and has no connection " +
                "with it. These are the libraries and fonts in the app.",
        )
        SettingsGroup(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            appParts.forEachIndexed { index, part ->
                if (index > 0) RowDivider()
                SettingsRow(
                    title = part.name,
                    support = "${part.owner.removeSuffix(".")}. ${part.licence.label}",
                    onClick = { opened = part.licence },
                    onClickLabel = "Read the licence",
                )
            }
        }
    }
    opened?.let { LicenceSheet(it, onClose = { opened = null }) }
}

@Composable
private fun LicenceSheet(licence: Licence, onClose: () -> Unit) {
    val text by produceState("", licence) { value = unwrapped(readLicence(licence)) }
    BottomSheet(onDismiss = onClose, paneTitle = licence.label, scrollable = true) {
        Column {
            SheetHeader(licence.label, onClose)
            SectionBlurb(text = text, modifier = Modifier.padding(top = DesignSpace.s8))
        }
    }
}
