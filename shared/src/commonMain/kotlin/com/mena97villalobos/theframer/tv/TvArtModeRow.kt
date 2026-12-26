package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.tokens.DesignSpace

/** Turns art mode on and off, and says which picture shows; nothing for a TV that does not say whether it is on. */
@Composable
internal fun ArtModeRow(
    state: TvArtModeState,
    pictures: List<TvPicture>,
    enabled: Boolean,
    onSwitch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOn = state.isOn ?: return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s8)) {
        SettingsGroup {
            SettingsSwitchRow(
                title = "Art mode",
                checked = isOn,
                onCheckedChange = onSwitch,
                support = state.support(isOn, pictures),
                enabled = enabled && !state.switching,
            )
        }
        state.notice?.let { NoticeBanner(it) }
    }
}

/** What the TV is doing, in one line. */
internal fun TvArtModeState.support(isOn: Boolean, pictures: List<TvPicture>): String = when {
    switching -> if (isOn) "Turning it off" else "Turning it on"

    !isOn -> "Off. The TV shows no art now."

    current == null -> "The TV is showing art."

    else -> pictures.find { it.contentId == current }?.let { "Showing now: ${it.displayTitle}" }
        ?: "Showing a picture that is not one of yours"
}
