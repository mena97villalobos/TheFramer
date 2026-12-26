package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.core.tapTarget
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.ValueSlider
import com.mena97villalobos.theframer.kit.landscape
import com.mena97villalobos.theframer.kit.screenGutter

/**
 * Near the thumb, and without a gesture, all that can be done to the crop: zoom, Rotate, an arrow for each way it can
 * go, and Reset, under a line for what there is to say about it, [head]. [canReset] is false while nothing was done to
 * the picture.
 */
@Composable
internal fun CropTools(
    geometry: CropGeometry,
    state: CropState,
    onCropChange: (CropState) -> Unit,
    onRotate: () -> Unit,
    onReset: () -> Unit,
    enabled: Boolean,
    canReset: Boolean,
    head: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val farther = geometry.zoomBy(state, 1 / ZOOM_STEP)
    val closer = geometry.zoomBy(state, ZOOM_STEP)
    // The buttons have no edges, so it is their glyphs and words that line up with the rest of the screen.
    val overhang = LocalDesignMetrics.current.let { (it.touchTarget - it.iconSize) / 2 }
    Column(modifier.fillMaxWidth().padding(horizontal = screenGutter - overhang)) {
        head(Modifier.padding(horizontal = overhang))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GhostIconButton(
                icon = DesignIcons.Minus,
                contentDescription = "Zoom out",
                onClick = { onCropChange(farther) },
                enabled = enabled && !farther.isAt(state),
            )
            ValueSlider(
                value = geometry.zoomShare(state),
                onValueChange = { onCropChange(geometry.withZoomShare(state, it)) },
                contentDescription = "Zoom",
                stateDescription = geometry.zoomLabel(state),
                modifier = Modifier.weight(1f),
                enabled = enabled && geometry.canZoom,
            )
            GhostIconButton(
                icon = DesignIcons.Plus,
                contentDescription = "Zoom in",
                onClick = { onCropChange(closer) },
                enabled = enabled && !closer.isAt(state),
            )
        }
        ToolRow {
            ToolButton("Rotate", onRotate, enabled = enabled, icon = FramerIcons.Rotate)
            MoveButtons(geometry, state, onCropChange, enabled = enabled)
            ToolButton("Reset", onReset, enabled = enabled && canReset)
        }
    }
}

/** An arrow for each way there is more of the picture; one that has arrived at the edge of it is off. */
@Composable
private fun MoveButtons(
    geometry: CropGeometry,
    state: CropState,
    onCropChange: (CropState) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // Room for all four at any zoom, so that nothing around them moves when zooming brings them: under the picture the
    // tools would grow upwards, and the next tap on a zoom button land on Reset. Beside it they grow downwards.
    val target = LocalDesignMetrics.current.touchTarget
    val line = if (landscape) Modifier else Modifier.height(target)
    Row(modifier.width(target * CropMove.entries.size).then(line), horizontalArrangement = Arrangement.Center) {
        geometry.movesAt(state).forEach { step ->
            val next = geometry.move(state, step)
            GhostIconButton(
                icon = step.icon,
                contentDescription = step.label,
                onClick = { onCropChange(next) },
                enabled = enabled && geometry.cropRect(next) != geometry.cropRect(state),
            )
        }
    }
}

private val CropMove.icon: ImageVector
    get() = when (this) {
        CropMove.Left -> DesignIcons.Back
        CropMove.Up -> DesignIcons.ChevronUp
        CropMove.Down -> DesignIcons.ChevronDown
        CropMove.Right -> DesignIcons.Forward
    }

/**
 * Three tools in a row: at the start, in the middle and at the end. Where they do not fit next to each other, with
 * large text or beside the picture, the middle one gets a line of its own below.
 */
@Composable
private fun ToolRow(modifier: Modifier = Modifier, tools: @Composable () -> Unit) {
    Layout(content = tools, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val (start, middle, end) = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val between = width - start.width - end.width
        val isOneLine = middle.width <= between
        val line = maxOf(start.height, end.height, if (isOneLine) middle.height else 0)
        layout(width, if (isOneLine) line else line + middle.height) {
            start.placeRelative(0, (line - start.height) / 2)
            end.placeRelative(width - end.width, (line - end.height) / 2)
            if (isOneLine) {
                middle.placeRelative(start.width + (between - middle.width) / 2, (line - middle.height) / 2)
            } else {
                middle.placeRelative((width - middle.width) / 2, line)
            }
        }
    }
}

/** A quiet button of the tools: [label], with an [icon] before it when there is one. */
@Composable
private fun ToolButton(label: String, onClick: () -> Unit, enabled: Boolean, icon: ImageVector? = null) {
    val colors = LocalDesignColors.current
    val metrics = LocalDesignMetrics.current
    val ink = if (enabled) colors.Ink else colors.TextFaint
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(metrics.radiusButton))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .tapTarget()
            .padding(horizontal = (metrics.touchTarget - metrics.iconSize) / 2),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Glyph(icon, contentDescription = null, size = metrics.iconSize, tint = ink)
        BasicText(label, style = sansStyle(DesignTypeScale.body, FontWeight.Medium, ink))
    }
}
