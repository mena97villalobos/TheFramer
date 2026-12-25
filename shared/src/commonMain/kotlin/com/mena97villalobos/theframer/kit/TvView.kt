package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.mena97villalobos.designsystem.core.shimmer
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors

/** The width over the height of the tallest well: a taller one would push the text under it off the screen. */
private const val TALLEST = 1f

/**
 * A picture from [model], a copy about as wide as the phone, as the TV shows it when it is sent without adjusting it:
 * the same part of it, without the black border some museums photograph a canvas on. [standIn] is a smaller copy that
 * is there sooner, such as the one a tile has shown. The well pulses until either has come and shows a plain glyph
 * when neither does; [state] says so, and can show the whole picture instead.
 *
 * It takes the width it is given, or less where the height is short, in the TV's shape. Only the whole picture has its
 * own, so that it is not shown smaller than the part; one that is taller than it is wide stands in a square.
 */
@Composable
internal fun TvView(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    standIn: Any? = null,
    state: TvViewState = remember(model) { TvViewState() },
) {
    val colors = LocalDesignColors.current
    LaunchedEffect(state, state.loaded) { state.measure() }
    val aspect = if (state.showsWhole) maxOf(state.shape ?: PANEL_ASPECT, TALLEST) else PANEL_ASPECT
    Box(modifier.aspectRatio(aspect), contentAlignment = Alignment.Center) {
        val pulse = if (state.isShown || state.hasFailed) Modifier else Modifier.shimmer()
        Box(pulse.matchParentSize().background(colors.NeutralFill))
        if (state.hasFailed) Glyph(DesignIcons.Image, contentDescription = null, tint = colors.TextSubtler)
        key(state.attempt) {
            if (standIn != null) Copy(standIn, contentDescription = null, state, isVisible = true, state::onStandIn)
            Copy(model, contentDescription, state, isVisible = state.isReady, state::onPicture)
        }
    }
}

/** One copy of the picture, the way [state] says. The large one stays invisible until its crop is known. */
@Composable
private fun Copy(
    model: Any?,
    contentDescription: String?,
    state: TvViewState,
    isVisible: Boolean,
    onState: (AsyncImagePainter.State) -> Unit,
) {
    val crop = state.crop.takeUnless { state.showsWhole }
    val context = LocalPlatformContext.current
    AsyncImage(
        // Without the loader's crossfade: it scales what it fades by the content scale once more, which does nothing
        // to Crop or Fit but stretches a picture under the scale of a TvCrop.
        model = remember(context, model) { ImageRequest.Builder(context).data(model).crossfade(false).build() },
        contentDescription = contentDescription,
        modifier = Modifier.fillMaxSize(),
        onState = onState,
        alignment = crop?.alignment ?: Alignment.Center,
        contentScale = crop?.scale ?: if (state.showsWhole) ContentScale.Fit else ContentScale.Crop,
        alpha = if (isVisible) 1f else 0f,
    )
}
