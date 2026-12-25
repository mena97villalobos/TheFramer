package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.button.CircleIconButton
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.fit.rememberPhotoPicker
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.kit.screenGutter

@Composable
internal fun HomeScreen(
    services: AppServices,
    navigator: Navigator,
    onSend: (Artwork) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pickPhoto = rememberPhotoPicker { navigator.push(Route.Fit(it)) }
    ScreenScaffold(
        modifier = modifier,
        topBar = {
            TopBar(
                title = "TheFramer",
                actions = {
                    CircleIconButton(DesignIcons.Settings, "Settings", { navigator.push(Route.Settings) })
                },
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // Inside the scroll: the list runs under the gesture bar while scrolling and ends above it.
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = screenGutter, vertical = DesignSpace.s16),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s24),
        ) {
            SettingsGroup {
                SettingsRow(title = "Choose a photo", support = "From this phone", onClick = pickPhoto)
                RowDivider()
                SettingsRow(
                    title = "Browse the gallery",
                    support = "Free-to-use art from museums and NASA",
                    onClick = { navigator.push(Route.Gallery()) },
                )
                RowDivider()
                SettingsRow(title = "TV", support = "Find and pair your Frame", onClick = { navigator.push(Route.Tv) })
            }
        }
    }
}
