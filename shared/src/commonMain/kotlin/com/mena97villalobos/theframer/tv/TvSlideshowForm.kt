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
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter

private val SOURCES = listOf(
    Segment(SlideshowSource.Off, "Off"),
    Segment(SlideshowSource.AllPhotos, "All"),
    Segment(SlideshowSource.Picked, "My picks"),
)

/** The TV's slideshow: what it runs now, and what to change. */
@Composable
internal fun SlideshowForm(
    state: TvSlideshowState,
    slideshow: TvSlideshowController,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = screenGutter, vertical = DesignSpace.s8)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
    ) {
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
        SourcePicker(state.choice.source) { source -> slideshow.choose { it.copy(source = source) } }
        SectionBlurb(
            text = when (state.choice.source) {
                SlideshowSource.Picked ->
                    "The pictures you marked as My pick. Favourites you chose on the TV itself count too."

                SlideshowSource.AllPhotos -> "Every picture under My Photos on the TV."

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

/** Three equal parts, or chips where large text would cut the words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourcePicker(selected: SlideshowSource, onSelect: (SlideshowSource) -> Unit) {
    if (largeText) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            SOURCES.forEach { (source, label) ->
                SelectChip(label, source == selected, { onSelect(source) }, role = Role.RadioButton)
            }
        }
    } else {
        SegmentedPicker(SOURCES, selected, onSelect)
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
