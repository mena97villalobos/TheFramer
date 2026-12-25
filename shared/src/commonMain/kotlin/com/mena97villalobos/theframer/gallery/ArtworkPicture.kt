package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.TvView
import com.mena97villalobos.theframer.kit.TvViewState
import com.mena97villalobos.theframer.kit.largeText

private const val TV_VIEW = "TV view"
private const val WHOLE = "Whole picture"

/** The picture as the TV will show it, or all of it, with a way out when it does not load. */
@Composable
internal fun ArtworkPicture(artwork: Artwork, view: TvViewState, modifier: Modifier = Modifier) {
    Box(modifier) {
        TvView(
            model = artwork.previewUrl,
            contentDescription = artwork.spokenName,
            // The tile's copy is on the phone already, so the screen opens with a picture.
            standIn = artwork.thumbnailUrl,
            state = view,
        )
        if (view.hasFailed) PictureFailure(view::retry, Modifier.matchParentSize())
    }
}

@Composable
private fun PictureFailure(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalDesignColors.current
    Column(
        modifier = modifier.background(colors.NeutralFill).padding(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "The picture did not load.",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            // A blurb's own ink is too faint on this fill in the light theme.
            style = sansStyle(DesignTypeScale.body, color = colors.TextSubtler),
        )
        OutlineButton("Try again", onRetry)
    }
}

/** Which way the picture is shown. The two labels are too long for two halves of one row in large text. */
@Composable
internal fun PictureSwitch(view: TvViewState, modifier: Modifier = Modifier) {
    if (largeText) {
        FlowRow(
            modifier = modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            SelectChip(TV_VIEW, !view.showsWhole, onClick = { view.showsWhole = false }, role = Role.RadioButton)
            SelectChip(WHOLE, view.showsWhole, onClick = { view.showsWhole = true }, role = Role.RadioButton)
        }
    } else {
        SegmentedPicker(
            segments = listOf(Segment(false, TV_VIEW), Segment(true, WHOLE)),
            selected = view.showsWhole,
            onSelect = { view.showsWhole = it },
            modifier = modifier,
        )
    }
}
