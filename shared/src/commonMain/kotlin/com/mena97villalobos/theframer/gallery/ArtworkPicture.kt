package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.settings.Segment
import com.mena97villalobos.designsystem.settings.SegmentedPicker
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.largeText

/**
 * The picture in the TV's shape: the part of it the TV would show, or all of it. The tile's copy, which is there
 * already, stands in until the larger one has come.
 */
@Composable
internal fun ArtworkPicture(artwork: Artwork, state: ArtworkPictureState, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT), contentAlignment = Alignment.Center) {
        if (state.failed) {
            PictureFailure(state::retry, Modifier.fillMaxSize())
        } else {
            key(state.attempt) {
                val scale = if (state.whole) ContentScale.Fit else ContentScale.Crop
                Picture(
                    model = artwork.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = scale,
                    onShow = state::onShow,
                )
                AsyncImage(
                    model = artwork.previewUrl,
                    contentDescription = artwork.spokenName,
                    modifier = Modifier.fillMaxSize(),
                    onState = { copy ->
                        if (copy is AsyncImagePainter.State.Success) state.onShow(copy)
                        if (copy is AsyncImagePainter.State.Error) state.onPreviewFail()
                    },
                    contentScale = scale,
                )
            }
        }
    }
}

@Composable
private fun PictureFailure(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(LocalDesignColors.current.NeutralFill).padding(DesignSpace.s12),
        verticalArrangement = Arrangement.spacedBy(DesignSpace.s12, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SectionBlurb("The picture did not load.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        OutlineButton("Try again", onRetry)
    }
}

private const val ON_TV = "On the TV"
private const val WHOLE = "Whole picture"

/** Which way the picture is shown. The two words are too long for one row of equal halves in large text. */
@Composable
internal fun PictureSwitch(state: ArtworkPictureState, modifier: Modifier = Modifier) {
    if (largeText) {
        FlowRow(
            modifier = modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            SelectChip(ON_TV, selected = !state.whole, onClick = { state.whole = false }, role = Role.RadioButton)
            SelectChip(WHOLE, selected = state.whole, onClick = { state.whole = true }, role = Role.RadioButton)
        }
    } else {
        SegmentedPicker(
            segments = listOf(Segment(false, ON_TV), Segment(true, WHOLE)),
            selected = state.whole,
            onSelect = { state.whole = it },
            modifier = modifier,
        )
    }
}
