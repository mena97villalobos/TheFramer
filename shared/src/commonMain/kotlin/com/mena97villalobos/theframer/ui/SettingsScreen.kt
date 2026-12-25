package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.ScreenFooter
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.settings.SettingsScaffold
import com.mena97villalobos.designsystem.settings.SettingsSection
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.appVersionName
import com.mena97villalobos.theframer.kit.SheetHeader
import com.mena97villalobos.theframer.tv.TvLink

private val THEME_SEGMENTS = listOf(
    Segment(ThemeMode.System, "System"),
    Segment(ThemeMode.Light, "Light"),
    Segment(ThemeMode.Dark, "Dark"),
)

private const val HOW_SENDING_WORKS = "How sending works"

/** The TV, how the app looks, and what it is made of: things that are set or read once. */
@Composable
internal fun SettingsScreen(
    tv: TvLink,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    navigator: Navigator,
    modifier: Modifier = Modifier,
) {
    var explaining by remember { mutableStateOf(false) }
    val version = remember { appVersionName() }
    SettingsScaffold(
        eyebrow = "TheFramer",
        title = "Settings",
        backLabel = "Back",
        onBack = navigator.pop,
        modifier = modifier,
    ) {
        SettingsSection(label = "TV") {
            SettingsGroup { TvRow(tv, onOpen = { navigator.push(Route.Tv) }) }
        }
        SettingsSection(label = "Appearance") {
            SettingsGroup(roomy = true) {
                SegmentedPicker(segments = THEME_SEGMENTS, selected = themeMode, onSelect = onThemeMode)
            }
        }
        SettingsSection(label = "About") {
            SettingsGroup {
                SettingsRow(
                    title = "Picture sources",
                    support = "Museums, libraries and their licences",
                    onClick = { navigator.push(Route.Sources) },
                    onClickLabel = "Open",
                )
                RowDivider()
                SettingsRow(title = HOW_SENDING_WORKS, onClick = { explaining = true }, onClickLabel = "Read")
            }
        }
        ScreenFooter("Version $version", Modifier.windowInsetsPadding(WindowInsets.navigationBars))
    }
    if (explaining) HowSendingWorks(onClose = { explaining = false })
}

@Composable
private fun HowSendingWorks(onClose: () -> Unit) {
    BottomSheet(onDismiss = onClose, paneTitle = HOW_SENDING_WORKS, wrapContent = true, scrollable = true) {
        Column {
            SheetHeader(HOW_SENDING_WORKS, onClose)
            SectionBlurb(
                text = "Samsung does not publish how art mode works, so a TV update could stop sending from working. " +
                    "It has worked on a 2026 Frame. Pictures go straight from this phone to the TV over your Wi-Fi.",
                modifier = Modifier.padding(top = DesignSpace.s8),
            )
        }
    }
}
