package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.PANEL_ASPECT

/**
 * How much wider the picture's side of a wide screen is than the side with the tools. A phone on its side is so low
 * that the picture does not need more, and this leaves the tools the width for each of their rows.
 */
private const val STAGE_SHARE = 1.05f

/** How wide the side with the tools is on a wide screen of [windowWidth], for what has to line up with them. */
@Composable
internal fun toolsWidth(windowWidth: Dp): Dp {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val sides = LocalLayoutDirection.current.let { insets.calculateLeftPadding(it) + insets.calculateRightPadding(it) }
    return (windowWidth - sides) / (1 + STAGE_SHARE)
}

/**
 * The picture with its tools: under it, or beside it on a [wide] screen, which is low. The TV's frame on the stage
 * keeps [frameSide] free at its sides.
 */
@Composable
internal fun EditorPanes(
    wide: Boolean,
    frameSide: Dp,
    stage: @Composable (Modifier) -> Unit,
    tools: @Composable () -> Unit,
) {
    if (wide) WidePanes(stage, tools) else TallPanes(frameSide, stage, tools)
}

/**
 * The stage takes what the tools leave, but never less than the TV's frame needs to be as wide as it can: on a small
 * phone, or in large text, it is the tools that scroll.
 */
@Composable
private fun TallPanes(frameSide: Dp, stage: @Composable (Modifier) -> Unit, tools: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val forStage = (maxWidth - frameSide * 2) / PANEL_ASPECT
        // In a window that is hardly higher than it is wide, half of it is better than nothing for the tools.
        val forTools = maxOf(maxHeight - forStage, maxHeight / 2)
        Column(Modifier.fillMaxSize()) {
            stage(Modifier.weight(1f).fillMaxWidth())
            Box(Modifier.heightIn(max = forTools).verticalScroll(rememberScrollState()).padding(top = DesignSpace.s8)) {
                tools()
            }
        }
    }
}

@Composable
private fun WidePanes(stage: @Composable (Modifier) -> Unit, tools: @Composable () -> Unit) {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        stage(Modifier.weight(STAGE_SHARE).fillMaxHeight().windowInsetsPadding(bottom))
        // The inset is inside the scroll: the column runs under the gesture bar while scrolling and ends above it.
        Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).windowInsetsPadding(bottom)) {
            tools()
        }
    }
}
