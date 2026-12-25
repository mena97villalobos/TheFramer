package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsScaffold
import com.mena97villalobos.designsystem.settings.SettingsSection

private val THEME_SEGMENTS = listOf(
    Segment(ThemeMode.System, "System"),
    Segment(ThemeMode.Light, "Light"),
    Segment(ThemeMode.Dark, "Dark"),
)

/** What is set once: how the app looks. */
@Composable
internal fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScaffold(eyebrow = "TheFramer", title = "Settings", backLabel = "Back", onBack = onBack, modifier) {
        SettingsSection(label = "Appearance") {
            SettingsGroup(roomy = true) {
                SegmentedPicker(segments = THEME_SEGMENTS, selected = themeMode, onSelect = onThemeMode)
            }
        }
    }
}
