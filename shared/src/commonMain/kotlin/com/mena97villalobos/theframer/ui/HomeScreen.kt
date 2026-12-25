package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.ScreenHeader
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.settings.SettingsSection
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.rememberPhotoPicker
import com.mena97villalobos.theframer.gallery.SavedArtworks
import com.mena97villalobos.theframer.tv.TvLink

private val THEME_SEGMENTS = listOf(
    Segment(ThemeMode.System, "System"),
    Segment(ThemeMode.Light, "Light"),
    Segment(ThemeMode.Dark, "Dark"),
)

@Composable
fun HomeScreen(
    exports: ExportLibrary,
    saved: SavedArtworks,
    tv: TvLink,
    onPick: (ImageSource) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTv: () -> Unit,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pickPhoto = rememberPhotoPicker(onPick)
    ScreenScaffold(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                // Inside the scroll: the list runs under the gesture bar while scrolling and ends above it.
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(DesignSpace.s16),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s24),
        ) {
            ScreenHeader(eyebrow = "Samsung The Frame", title = "TheFramer")
            SettingsGroup {
                SettingsRow(
                    title = "Fit a photo",
                    support = "Pick a photo and fill the 3840 x 2160 screen with no margins",
                    onClick = pickPhoto,
                )
                RowDivider()
                SettingsRow(
                    title = "Gallery",
                    support = "Free-to-use paintings, photographs and illustrations from museums and NASA",
                    onClick = onOpenGallery,
                )
                RowDivider()
                SettingsRow(
                    title = "TV connection",
                    support = "Find and pair your Frame",
                    onClick = onOpenTv,
                )
            }
            SettingsSection(label = "Appearance") {
                SettingsGroup(roomy = true) {
                    SegmentedPicker(segments = THEME_SEGMENTS, selected = themeMode, onSelect = onThemeMode)
                }
            }
        }
    }
}
