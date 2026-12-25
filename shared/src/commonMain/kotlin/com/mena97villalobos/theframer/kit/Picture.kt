package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.core.shimmer
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale

private enum class PicturePhase { Loading, Shown, Failed }

/**
 * A picture from [model] (a URL, a file or bytes) in a quiet well of the size [modifier] gives it: the well pulses
 * while the picture loads, and shows a plain glyph when it does not come. A screen that can offer more than the glyph
 * learns it from [onFail].
 */
@Composable
internal fun Picture(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onShow: (AsyncImagePainter.State.Success) -> Unit = {},
    onFail: () -> Unit = {},
) {
    var phase by remember(model) { mutableStateOf(PicturePhase.Loading) }
    val colors = LocalDesignColors.current
    Box(modifier, contentAlignment = Alignment.Center) {
        val pulse = if (phase == PicturePhase.Loading) Modifier.shimmer() else Modifier
        Box(pulse.matchParentSize().background(colors.NeutralFill))
        if (phase == PicturePhase.Failed) Glyph(DesignIcons.Image, contentDescription = null, tint = colors.TextSubtler)
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
            onState = { state ->
                phase = when (state) {
                    is AsyncImagePainter.State.Success -> PicturePhase.Shown
                    is AsyncImagePainter.State.Error -> PicturePhase.Failed
                    else -> PicturePhase.Loading
                }
                if (state is AsyncImagePainter.State.Success) onShow(state)
                if (state is AsyncImagePainter.State.Error) onFail()
            },
        )
    }
}

/**
 * A picture in the TV's shape with its [title] and [support] under it; the whole tile opens it. The title keeps the
 * room of [titleLines] lines even when it is short, so that tiles side by side are of one height.
 */
@Composable
internal fun ArtTile(
    title: String,
    support: String,
    model: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleLines: Int = 2,
    badge: (@Composable BoxScope.() -> Unit)? = null,
) {
    val colors = LocalDesignColors.current
    SectionCard(modifier = modifier, onClick = onClick, onClickLabel = "Open") {
        Column {
            Box {
                // The title below says what it is, so the picture stays silent for a screen reader.
                Picture(model, contentDescription = null, Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT))
                badge?.invoke(this)
            }
            Column(Modifier.padding(horizontal = DesignSpace.s12, vertical = DesignSpace.s10)) {
                BasicText(
                    text = title,
                    style = sansStyle(DesignTypeScale.body, FontWeight.Medium),
                    overflow = TextOverflow.Ellipsis,
                    minLines = titleLines,
                    maxLines = titleLines,
                )
                BasicText(
                    text = support,
                    style = sansStyle(DesignTypeScale.footnote, color = colors.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
