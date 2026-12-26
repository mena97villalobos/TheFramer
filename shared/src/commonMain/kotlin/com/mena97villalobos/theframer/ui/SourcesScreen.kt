package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsScaffold
import com.mena97villalobos.theframer.gallery.availableSources

/** Where the gallery's pictures come from, and why they are free to use. */
@Composable
internal fun SourcesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val lines = remember { sourceLines(availableSources()) }
    SettingsScaffold(
        eyebrow = "Settings",
        title = "Picture sources",
        backLabel = "Back",
        onBack = onBack,
        modifier = modifier,
    ) {
        SectionBlurb(
            "Every picture may be shown at home, and most are free for any use. Its credit, page and licence are " +
                "with its details. No museum or agency listed here takes part in this app or endorses it.",
        )
        SettingsGroup(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            lines.forEachIndexed { index, line ->
                if (index > 0) RowDivider()
                ListRow(title = line.name, support = line.detail)
            }
        }
    }
}
