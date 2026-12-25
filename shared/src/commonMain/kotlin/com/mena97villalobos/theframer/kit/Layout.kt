package com.mena97villalobos.theframer.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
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
