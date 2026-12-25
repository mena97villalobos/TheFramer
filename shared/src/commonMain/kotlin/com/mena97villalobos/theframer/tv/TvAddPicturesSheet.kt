package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.MeterBar
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.component.SelectableTile
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.untitledName
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.SheetHeader

private const val PERCENT = 100

/** The two ways to a picture that is not on the phone's list yet: a photo of the user's own, or the gallery. */
internal class NewPictureWays(val onChoosePhoto: () -> Unit, val onOpenGallery: () -> Unit)

/**
 * The ways to a new picture, and the ones kept on the phone, to send several at once. [onTv] has the paths of those
 * that are on the TV already. Closing it does not stop a send.
 */
@Composable
internal fun AddPicturesSheet(
    state: TvBatchState,
    batch: TvBatchSendController,
    onTv: Set<String>,
    ways: NewPictureWays,
    onClose: () -> Unit,
) {
    LaunchedEffect(batch) { batch.loadExports() }
    LaunchedEffect(batch, onTv) { batch.leaveOut(onTv) }
    BottomSheet(
        onDismiss = onClose,
        paneTitle = "Add pictures",
        heightFraction = sheetHeight,
        wrapContent = state.exports.isEmpty(),
    ) {
        SheetHeader(title = "Add pictures", onClose = onClose)
        if (state.exports.isEmpty()) {
            Column(
                modifier = Modifier.padding(top = DesignSpace.s12, bottom = DesignSpace.s24),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
            ) {
                NewPictures(ways, onClose)
                SectionBlurb("The pictures you send or save are kept here, to send several at once.", subdued = true)
            }
        } else {
            ExportGrid(
                state = state,
                batch = batch,
                onTv = onTv,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = DesignSpace.s12),
                ahead = { NewPictures(ways, onClose) },
            )
            SendBar(state, batch)
        }
    }
}

/** The rows the home screen has for it. Both lead away from here, so the sheet closes: it would cover the way back. */
@Composable
private fun NewPictures(ways: NewPictureWays, onClose: () -> Unit) {
    val photo: @Composable () -> Unit = {
        SettingsRow(
            title = "Choose a photo",
            support = "From this phone",
            onClick = {
                onClose()
                ways.onChoosePhoto()
            },
            onClickLabel = "Open",
        )
    }
    val gallery: @Composable () -> Unit = {
        SettingsRow(
            title = "Browse the gallery",
            support = "Free-to-use art from museums and NASA",
            onClick = {
                onClose()
                ways.onOpenGallery()
            },
            onClickLabel = "Open",
        )
    }
    if (wideWindow) {
        Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
            SettingsGroup(Modifier.weight(1f)) { photo() }
            SettingsGroup(Modifier.weight(1f)) { gallery() }
        }
    } else {
        SettingsGroup {
            photo()
            RowDivider()
            gallery()
        }
    }
}

/** The pictures on the phone, the ones that can be sent first, with [ahead] scrolling along before them. */
@Composable
private fun ExportGrid(
    state: TvBatchState,
    batch: TvBatchSendController,
    onTv: Set<String>,
    modifier: Modifier = Modifier,
    ahead: @Composable () -> Unit,
) {
    val sending = state.progress != null
    val exports = remember(state.exports, onTv) { state.exports.sortedBy { it.path in onTv } }
    val help = when {
        exports.all { it.path in onTv } -> "These are all on the TV already."

        // On a phone on its side the room goes to the pictures, whose empty circles say as much.
        wideWindow -> null

        else -> "Select the pictures to send."
    }
    LazyVerticalGrid(
        columns = pictureColumns(),
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
    ) {
        state.notice?.let { notice -> wideItem("notice") { NoticeBanner(notice) } }
        wideItem("ahead", ahead)
        wideItem("recent") {
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
                SectionLabel("Recent")
                help?.let { SectionBlurb(it, subdued = true) }
            }
        }
        items(exports, key = { it.path }) { export ->
            ExportTile(
                export = export,
                onTv = export.path in onTv,
                selected = export.path in state.selected,
                onClick = { if (!sending) batch.toggle(export.path) },
            )
        }
    }
}

@Composable
private fun ExportTile(export: KeptExport, onTv: Boolean, selected: Boolean, onClick: () -> Unit) {
    val title = export.title ?: untitledName(export.hasNote)
    val description = listOfNotNull(title, export.artist ?: export.savedAtLabel).joinToString(", ")
    val file = "file://${export.path}"
    val sized = Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT)
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
        if (onTv) {
            OnTvTile(file, description, sized)
        } else {
            SelectableTile(
                selected = selected,
                onClick = onClick,
                selecting = true,
                onClickLabel = if (selected) "Leave out" else "Select",
                modifier = sized,
            ) {
                Picture(file, description, Modifier.fillMaxSize())
            }
        }
        // The tile above says it already.
        BasicText(
            text = title,
            modifier = Modifier.clearAndSetSemantics { },
            style = sansStyle(DesignTypeScale.footnote, color = LocalDesignColors.current.TextSubtle),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A picture the TV has: there is nothing to send, so there is nothing to select. */
@Composable
private fun OnTvTile(file: String, description: String, modifier: Modifier = Modifier) {
    val corners = RoundedCornerShape(LocalDesignMetrics.current.radiusTile)
    Box(modifier.clip(corners).semantics(mergeDescendants = true) { }) {
        Picture(file, description, Modifier.fillMaxSize().alpha(AWAY_ALPHA))
        PictureBadge(FramerIcons.Tv, "On the TV", Modifier.padding(DesignSpace.s6))
    }
}

@Composable
private fun PicksSwitch(state: TvBatchState, batch: TvBatchSendController, modifier: Modifier = Modifier) {
    SettingsGroup(modifier) {
        SettingsSwitchRow(
            title = "Add to My picks",
            support = MY_PICKS_SUPPORT,
            checked = state.addToSlideshow,
            onCheckedChange = batch::setAddToSlideshow,
            enabled = state.progress == null,
        )
    }
}

/** The button or the progress, and what else the send does; in one row on a phone on its side, to leave room above. */
@Composable
private fun SendBar(state: TvBatchState, batch: TvBatchSendController) {
    val padding = Modifier.fillMaxWidth().padding(top = DesignSpace.s12, bottom = DesignSpace.s16)
    if (wideWindow) {
        Row(padding, Arrangement.spacedBy(DesignSpace.s16), Alignment.CenterVertically) {
            PicksSwitch(state, batch, Modifier.weight(1f))
            SendAction(state, batch, Modifier.weight(1f))
        }
    } else {
        Column(padding, Arrangement.spacedBy(DesignSpace.s12)) {
            PicksSwitch(state, batch)
            SendAction(state, batch, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SendAction(state: TvBatchState, batch: TvBatchSendController, modifier: Modifier = Modifier) {
    val progress = state.progress
    if (progress == null) {
        val count = state.selected.size
        SolidButton(
            text = if (count == 0) "Send pictures" else "Send ${pictureCount(count)}",
            onClick = batch::sendSelected,
            enabled = count > 0,
            modifier = modifier,
        )
    } else {
        Column(modifier.keepScreenOn(), verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
            val percent = progress.fraction?.let { ", ${(it * PERCENT).toInt()}%" }.orEmpty()
            MeterBar(progress.line + percent, progress.fraction)
            TextActionButton("Cancel", batch::cancel)
        }
    }
}
