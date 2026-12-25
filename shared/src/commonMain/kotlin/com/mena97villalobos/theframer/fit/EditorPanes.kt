package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.tokens.DesignSpace

/**
 * How much wider the picture's side of a wide screen is than the side with the tools. A phone on its side is so low
 * that the picture does not need more, and this leaves the tools the width for both buttons next to each other.
 */
private const val STAGE_SHARE = 1.4f

/** The picture with its tools: under it, or on a [wide] screen, which is low, beside it together with the [actions]. */
@Composable
internal fun EditorPanes(
    wide: Boolean,
    stage: @Composable (Modifier) -> Unit,
    tools: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    if (wide) WidePanes(stage, tools, actions) else TallPanes(stage, tools)
}

/** The stage takes what the tools leave; the scaffold pins the actions below. */
@Composable
private fun TallPanes(stage: @Composable (Modifier) -> Unit, tools: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        stage(Modifier.weight(1f).fillMaxWidth())
        Box(Modifier.padding(top = DesignSpace.s8)) { tools() }
    }
}

@Composable
private fun WidePanes(
    stage: @Composable (Modifier) -> Unit,
    tools: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        stage(Modifier.weight(STAGE_SHARE).fillMaxHeight().windowInsetsPadding(bottom))
        // The inset is inside the scroll: the column runs under the gesture bar while scrolling and ends above it.
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).windowInsetsPadding(bottom),
        ) {
            tools()
            actions()
        }
    }
}
