package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.BusyMessage
import com.mena97villalobos.theframer.kit.screenGutter

private val SOURCES = listOf(
    Segment(SlideshowSource.Off, "Off"),
    Segment(SlideshowSource.AllPhotos, "All"),
    Segment(SlideshowSource.Picked, "My picks"),
)

/** The TV's slideshow: what it runs now, and what to change. [header] goes first and scrolls along. */
@Composable
internal fun SlideshowForm(
    state: TvSlideshowState,
    slideshow: TvSlideshowController,
    connected: Boolean,
    header: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = screenGutter, vertical = DesignSpace.s8)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
    ) {
        header?.invoke()
        // The first answer fills the form in, so there is nothing to choose from before it.
        if (state.loading && state.reported == null && !state.edited) {
            BusyMessage("Asking the TV about its slideshow", Modifier.fillMaxWidth())
            return@Column
        }
        SectionBlurb(
            text = state.reported?.let { "Now: ${describe(it)}" } ?: "The TV did not say what its slideshow is doing.",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        state.notice?.takeIf { it.tone != NoticeTone.Done }?.let { NoticeBanner(it) }
        SegmentedPicker(SOURCES, state.choice.source, { source -> slideshow.choose { it.copy(source = source) } })
        SectionBlurb(
            text = when (state.choice.source) {
                SlideshowSource.Picked -> "Pictures you added here, and any marked as favourite on the TV."
                SlideshowSource.AllPhotos -> "Every picture on the TV that you or this app put there."
                else -> "The TV stays on one picture."
            },
            subdued = true,
        )
        if (state.choice.source != SlideshowSource.Off) ChangeEvery(state, slideshow)
        if (wideWindow) {
            ApplyButton(state, connected, slideshow, Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChangeEvery(state: TvSlideshowState, slideshow: TvSlideshowController) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("Change every")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            state.intervals.forEach { minutes ->
                SelectChip(
                    text = minutesLabel(minutes),
                    selected = minutes == state.choice.minutes,
                    onClick = { slideshow.choose { it.copy(minutes = minutes) } },
                    role = Role.RadioButton,
                )
            }
        }
        SettingsGroup {
            SettingsSwitchRow(
                title = "Shuffle",
                support = "Off shows them in the order the TV keeps them.",
                checked = state.choice.shuffle,
                onCheckedChange = { shuffle -> slideshow.choose { it.copy(shuffle = shuffle) } },
            )
        }
    }
}

/** The bar under the form. */
@Composable
internal fun ApplyBar(state: TvSlideshowState, connected: Boolean, slideshow: TvSlideshowController) {
    val sized = Modifier.fillMaxWidth().padding(horizontal = screenGutter, vertical = DesignSpace.s12)
    ApplyButton(state, connected, slideshow, sized)
}

@Composable
private fun ApplyButton(
    state: TvSlideshowState,
    connected: Boolean,
    slideshow: TvSlideshowController,
    modifier: Modifier = Modifier,
) {
    SolidButton(
        text = if (state.applying) "Setting it on the TV" else "Apply",
        onClick = slideshow::apply,
        modifier = modifier,
        enabled = connected && state.canApply,
    )
}
