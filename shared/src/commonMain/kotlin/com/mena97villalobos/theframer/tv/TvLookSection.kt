package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.theme.monoStyle
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.ValueSlider
import com.mena97villalobos.theframer.tv.protocol.ArtLookSetting
import com.mena97villalobos.theframer.tv.protocol.ArtSettings
import com.mena97villalobos.theframer.tv.protocol.SleepTimer
import kotlin.math.roundToInt

/** How the TV shows art and when its screen goes off; nothing at all for a TV that has no such settings. */
@Composable
internal fun LookSection(state: TvLookState, look: TvLookController, enabled: Boolean) {
    val settings = state.settings
    if (settings.isEmpty) return
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
        SectionLabel("Art mode")
        SectionBlurb("The TV changes when you let go. It counts for every picture it shows.", subdued = true)
        LookSlider("Brightness", ArtLookSetting.Brightness, settings, look, enabled)
        LookSlider("Colour tone", ArtLookSetting.ColourTone, settings, look, enabled)
        settings.roomLight?.let { follows ->
            SettingsGroup {
                SettingsSwitchRow(
                    title = "Follow the light in the room",
                    support = "The TV makes art brighter or darker by itself.",
                    checked = follows,
                    onCheckedChange = look::followRoomLight,
                    enabled = enabled,
                )
            }
        }
        settings.sleep?.let { SleepChoice(it, enabled, look::sleepAfter) }
        LookSlider("Motion sensitivity", ArtLookSetting.MotionSensitivity, settings, look, enabled)
        state.notice?.let { NoticeBanner(it) }
    }
}

/** After how long without anybody moving in front of the TV its screen goes off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepChoice(timer: SleepTimer, enabled: Boolean, onChoose: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
        SectionLabel("Screen off when nobody moves")
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            (listOf(null) + timer.options).forEach { minutes ->
                SelectChip(
                    text = minutes?.let(::minutesLabel) ?: "Never",
                    selected = minutes == timer.minutes,
                    onClick = { onChoose(minutes) },
                    role = Role.RadioButton,
                    enabled = enabled,
                )
            }
        }
    }
}

/** The slider for [setting], called [name]; nothing when the TV does not have it. */
@Composable
private fun LookSlider(
    name: String,
    setting: ArtLookSetting,
    settings: ArtSettings,
    look: TvLookController,
    enabled: Boolean,
) {
    val current = settings.look[setting] ?: return
    Column {
        // The slider says both itself.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            BasicText(name, Modifier.weight(1f), style = sansStyle(DesignTypeScale.body, FontWeight.Medium))
            BasicText("${current.value}", style = monoStyle(DesignTypeScale.body))
        }
        ValueSlider(
            value = current.value.toFloat(),
            onValueChange = { look.move(setting, it.roundToInt()) },
            valueRange = current.range.first.toFloat()..current.range.last.toFloat(),
            step = 1f,
            enabled = enabled,
            contentDescription = name,
            stateDescription = "${current.value}, from ${current.range.first} to ${current.range.last}",
            onValueChangeFinished = { look.apply(setting) },
        )
    }
}
