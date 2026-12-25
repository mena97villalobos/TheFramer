package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.mena97villalobos.designsystem.tokens.DesignSpace

/** The space a list row keeps at its sides. [bleed] it, and the row's text stands on the line of the text around it. */
internal val RowInset: Dp = DesignSpace.s4

private const val WIDE_FACTOR = 14
private const val LOW_FACTOR = 12

/** A window from this width on has room for two rows of controls side by side... */
private val WideWindow = DesignSpace.s40 * WIDE_FACTOR

/** ...and one under this height has none to spare for them. */
private val LowWindow = DesignSpace.s40 * LOW_FACTOR

/** Whether a window is wide but low, like a phone on its side: there, each row of controls costs a row of pictures. */
internal fun isLowWindow(width: Dp, height: Dp): Boolean = width >= WideWindow && height < LowWindow

/** [isLowWindow] for the app's own window. */
internal val lowWindow: Boolean
    @Composable @ReadOnlyComposable
    get() {
        val window = LocalWindowInfo.current.containerSize
        return with(LocalDensity.current) { isLowWindow(window.width.toDp(), window.height.toDp()) }
    }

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
