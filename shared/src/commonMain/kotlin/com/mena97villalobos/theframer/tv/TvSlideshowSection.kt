package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import coil3.compose.AsyncImage
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.component.Checkbox
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.MeterBar
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.fit.formatFileSize

private const val PERCENT = 100
private val EXPORT_THUMB_WIDTH = DesignSpace.s40 * 2

private val SOURCES = listOf(
    Segment(SlideshowSource.Off, "Off"),
    Segment(SlideshowSource.AllPhotos, "All my photos"),
    Segment(SlideshowSource.Picked, "Picked"),
)

/** The TV's slideshow: what it runs now, and a form to change source, interval and order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SlideshowSection(state: TvSlideshowState, slideshow: TvSlideshowController) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("Slideshow")
        when {
            state.loading -> Waiting("Asking the TV about its slideshow...")
            state.reported != null -> SectionBlurb("Now: ${describe(state.reported)}", subdued = true)
            else -> SectionBlurb("The TV did not say what its slideshow is doing.", subdued = true)
        }
        SegmentedPicker(
            SOURCES,
            state.source.takeIf { it != SlideshowSource.Other } ?: SlideshowSource.Off,
            slideshow::chooseSource,
        )
        SectionBlurb(
            when (state.source) {
                SlideshowSource.Picked ->
                    "Goes through the TV's Favourites: the pictures you add under On the TV, and any you " +
                        "marked as favourite on the TV itself."

                SlideshowSource.AllPhotos -> "Goes through every picture in My Photos."

                else -> "The TV stays on one picture."
            },
            subdued = true,
        )
        if (state.source != SlideshowSource.Off) {
            SectionBlurb("Change picture every")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            ) {
                state.intervals.forEach { minutes ->
                    SelectChip(
                        text = minutesLabel(minutes),
                        selected = minutes == state.minutes,
                        onClick = { slideshow.chooseMinutes(minutes) },
                        role = Role.RadioButton,
                    )
                }
            }
            SettingsGroup {
                SettingsSwitchRow(
                    title = "Shuffle",
                    support = "Off shows them in the order the TV keeps them.",
                    checked = state.shuffle,
                    onCheckedChange = slideshow::setShuffle,
                )
            }
        }
        if (state.applying) {
            Waiting("Setting the slideshow on the TV...")
        } else {
            SolidButton("Apply to the TV", slideshow::apply, Modifier.fillMaxWidth(), enabled = !state.loading)
        }
        state.notice?.let { NoticeBanner(it) }
    }
}

/** Tick several kept exports and upload them in one go, optionally into the picked slideshow. */
@Composable
internal fun BatchSendSection(state: TvBatchState, batch: TvBatchSendController) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("Send several")
        if (state.exports.isEmpty()) {
            SectionBlurb(
                "The app keeps the last ten pictures you fit. Fit a photo or a painting, and it shows up here.",
                subdued = true,
            )
            return@Column
        }
        val sending = state.progress != null
        SectionCard {
            Column(Modifier.padding(horizontal = DesignSpace.s12, vertical = DesignSpace.s4)) {
                state.exports.forEachIndexed { index, export ->
                    if (index > 0) RowDivider()
                    ExportRow(export, export.path in state.selected, enabled = !sending) { batch.toggle(export.path) }
                }
            }
        }
        SettingsGroup {
            SettingsSwitchRow(
                title = "Add them to my picked slideshow",
                checked = state.addToSlideshow,
                onCheckedChange = batch::setAddToSlideshow,
                enabled = !sending,
            )
        }
        val progress = state.progress
        if (progress != null) {
            val percent = progress.fraction?.let { " ${(it * PERCENT).toInt()}%" }.orEmpty()
            MeterBar(caption = "Sending ${progress.index} of ${progress.total}$percent", fraction = progress.fraction)
        } else {
            val count = state.selected.size
            SolidButton(
                text = if (count == 0) "Pick pictures to send" else "Send $count to the TV",
                onClick = batch::sendSelected,
                enabled = count > 0,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        state.notice?.let { NoticeBanner(it) }
    }
}

@Composable
private fun ExportRow(export: KeptExport, selected: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    ListRow(
        title = export.savedAtLabel.ifBlank { "Fitted picture" },
        support = "${formatFileSize(export.sizeBytes)} JPEG",
        onClick = onToggle,
        onClickLabel = if (selected) "Untick" else "Tick",
        enabled = enabled,
        leading = {
            AsyncImage(
                model = "file://${export.path}",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(
                    EXPORT_THUMB_WIDTH,
                ).aspectRatio(FramePanel.WIDTH.toFloat() / FramePanel.HEIGHT),
            )
        },
        trailing = { Checkbox(checked = selected, onCheckedChange = null, enabled = enabled) },
    )
}
