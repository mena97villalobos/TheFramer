package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import com.mena97villalobos.designsystem.settings.ColorSwatch
import com.mena97villalobos.designsystem.theme.LightDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.readableOn
import com.mena97villalobos.designsystem.tokens.DesignSpace

/** The colours are drawn smaller than their touch target, with a gap that cuts the last one in two at 384 dp. */
internal val SwatchSize = DesignSpace.s32
internal val SwatchGap = DesignSpace.s18

/** How much of the colours shows while they are off: the swatches have no look for that. */
internal const val SWATCHES_OFF = 0.4f

/** The looks of the [PaintSwatch]es in [content]. */
@Composable
internal fun PaintSwatches(content: @Composable () -> Unit) {
    val colors = LocalDesignColors.current
    CompositionLocalProvider(
        LocalDesignMetrics provides LocalDesignMetrics.current.copy(swatchSize = SwatchSize),
        // The swatches' own outline is too faint for the four whites on a light page.
        LocalDesignColors provides colors.copy(CardBorder = colors.ControlBorder),
        content = content,
    )
}

/** One colour to choose, for what goes around a picture: [spoken] is what a screen reader calls it. */
@Composable
internal fun PaintSwatch(
    color: Color,
    spoken: String,
    selected: Boolean,
    onChoose: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    ColorSwatch(
        color = color,
        // The light theme's inks in both themes: the colours do not turn with the theme.
        checkInk = readableOn(color, dark = LightDesignColors.Ink, light = LightDesignColors.Cream),
        selected = selected,
        contentDescription = spoken,
        onClick = { if (enabled) onChoose() },
        modifier = modifier.semantics { if (!enabled) disabled() },
        sideGap = SwatchGap,
    )
}
