package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mena97villalobos.designsystem.component.MeterBar
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics

/** What the line over the tools says. */
internal sealed interface CropNote {
    data object None : CropNote

    /** The picture can be moved, and was not yet. */
    data object Movable : CropNote

    /** The crop has few pixels. */
    data object Soft : CropNote

    /** The picture is still on its way; [share] of it has arrived, null while nobody can say. */
    data class Opening(val caption: String, val share: Float?) : CropNote
}

/** What there is to say about the crop at [state]: that it is soft, or, on an [isUntouched] picture, that it moves. */
internal fun CropGeometry.noteAt(state: CropState, isUntouched: Boolean): CropNote = when {
    isSoft(state) -> CropNote.Soft
    isUntouched && movesAt(state).isNotEmpty() -> CropNote.Movable
    else -> CropNote.None
}

/**
 * The line between the picture and the tools. It is always as high as the longest thing it says, and as the choice that
 * takes its place with a margin: the picture above would otherwise jump, and under the fingers that are zooming it.
 */
@Composable
internal fun NoteLine(note: CropNote, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().heightIn(min = LocalDesignMetrics.current.touchTarget),
        contentAlignment = Alignment.CenterStart,
    ) {
        SoftWarning(
            text = "This part of the picture is small, so it may look soft on the TV.",
            isShown = note == CropNote.Soft,
        )
        when (note) {
            CropNote.Movable -> SectionBlurb("Drag the picture to choose the part the TV shows.")
            is CropNote.Opening -> MeterBar(note.caption, note.share, Modifier.fillMaxWidth(), live = true)
            CropNote.None, CropNote.Soft -> Unit
        }
    }
}

/** [text], which keeps its room while it is not [isShown], and is read out when it is. */
@Composable
internal fun SoftWarning(text: String, isShown: Boolean, modifier: Modifier = Modifier) {
    val spoken = if (isShown) {
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier.alpha(0f).clearAndSetSemantics {}
    }
    SectionBlurb(text, modifier.then(spoken))
}
