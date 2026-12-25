package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.MeterBar
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SelectableTile
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.untitledName
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.SheetHeader

private const val PERCENT = 100
private const val SHEET_HEIGHT = 0.86f

/** The pictures kept on the phone, to send several at once. Closing it does not stop a send. */
@Composable
internal fun AddPicturesSheet(state: TvBatchState, batch: TvBatchSendController, onClose: () -> Unit) {
    LaunchedEffect(batch) { batch.loadExports() }
    BottomSheet(
        onDismiss = onClose,
        paneTitle = "Add pictures",
        heightFraction = if (wideWindow) 1f else SHEET_HEIGHT,
        wrapContent = state.exports.isEmpty(),
    ) {
        SheetHeader(title = "Add pictures", onClose = onClose)
        if (state.exports.isEmpty()) {
            EmptyState(
                title = "No pictures on this phone yet",
                body = "Pictures you send are kept here.",
                modifier = Modifier.padding(vertical = DesignSpace.s16),
            )
        } else {
            ExportGrid(state, batch, Modifier.weight(1f).fillMaxWidth().padding(top = DesignSpace.s12))
            SendBar(state, batch)
        }
    }
}

@Composable
private fun ExportGrid(state: TvBatchState, batch: TvBatchSendController, modifier: Modifier = Modifier) {
    val sending = state.progress != null
    val wide = wideWindow
    LazyVerticalGrid(
        columns = pictureColumns(),
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
    ) {
        state.notice?.let { notice -> wideItem("notice") { NoticeBanner(notice) } }
        if (!wide) {
            wideItem("help") { SectionBlurb("Select the pictures to send.") }
            wideItem("slideshow") { SlideshowSwitch(state, batch) }
        }
        items(state.exports, key = { it.path }) { export ->
            ExportTile(
                export = export,
                selected = export.path in state.selected,
                onClick = { if (!sending) batch.toggle(export.path) },
            )
        }
    }
}

@Composable
private fun ExportTile(export: KeptExport, selected: Boolean, onClick: () -> Unit) {
    val title = export.title ?: untitledName(export.hasNote)
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
        SelectableTile(
            selected = selected,
            onClick = onClick,
            selecting = true,
            onClickLabel = if (selected) "Leave out" else "Select",
            modifier = Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT),
        ) {
            val description = listOfNotNull(title, export.artist ?: export.savedAtLabel).joinToString(", ")
            Picture("file://${export.path}", description, Modifier.fillMaxSize())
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

@Composable
private fun SlideshowSwitch(state: TvBatchState, batch: TvBatchSendController, modifier: Modifier = Modifier) {
    SettingsGroup(modifier) {
        SettingsSwitchRow(
            title = "Add to the slideshow",
            support = "To the pictures My picks goes through.",
            checked = state.addToSlideshow,
            onCheckedChange = batch::setAddToSlideshow,
            enabled = state.progress == null,
        )
    }
}

/** The button or the progress; beside the switch on a phone on its side, so that the pictures keep their room. */
@Composable
private fun SendBar(state: TvBatchState, batch: TvBatchSendController) {
    val padding = Modifier.fillMaxWidth().padding(top = DesignSpace.s12, bottom = DesignSpace.s16)
    if (wideWindow) {
        Row(padding, Arrangement.spacedBy(DesignSpace.s16), Alignment.CenterVertically) {
            SlideshowSwitch(state, batch, Modifier.weight(1f))
            SendAction(state, batch, Modifier.weight(1f))
        }
    } else {
        SendAction(state, batch, padding)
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
