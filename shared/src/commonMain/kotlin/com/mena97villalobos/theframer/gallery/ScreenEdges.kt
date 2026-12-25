package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.mena97villalobos.designsystem.tokens.DesignSpace

/** The space a list row keeps at its sides. [bleed] it, and the row's text stands on the line of the text around it. */
internal val RowInset: Dp = DesignSpace.s4

/** What the screen's own bars leave to its content: the sides, for a phone on its side, and the gesture bar. */
internal val bodyInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/** Makes this wider than the space it is given by [extra] on both sides, over the padding around it. */
internal fun Modifier.bleed(extra: Dp): Modifier = layout { measurable, constraints ->
    val side = extra.roundToPx()
    val width = constraints.maxWidth + 2 * side
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}
