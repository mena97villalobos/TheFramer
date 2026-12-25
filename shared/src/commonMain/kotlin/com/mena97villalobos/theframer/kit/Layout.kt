package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.theframer.core.FramePanel

/** The TV panel's width over its height: the shape every picture is shown in. */
internal const val PANEL_ASPECT = FramePanel.WIDTH.toFloat() / FramePanel.HEIGHT

private const val LARGE_TEXT_SCALE = 1.5f

/** The space between the content and the screen's sides: the top bar's own, so both line up. */
internal val screenGutter: Dp
    @Composable @ReadOnlyComposable
    get() = LocalDesignMetrics.current.screenPad

/** Whether the phone's text is so large that rows and grids need the room of two. */
internal val largeText: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE

/** Whether the window is wider than it is tall, so that a picture goes beside its text and not above it. */
internal val landscape: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalWindowInfo.current.containerSize.let { it.width > it.height }

/**
 * The strips at the sides that content keeps clear of: in landscape the camera cutout, and a navigation bar on the
 * side. The scaffold's bars pad for them on their own; its content does not.
 */
internal val sideInsets: WindowInsets
    @Composable
    get() = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
