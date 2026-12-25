package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.core.tapTarget
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.input.DesignSlider
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.screenGutter

/**
 * Zoom, Rotate and Reset, near the thumb: everything the gestures do to the crop's size, without a pinch, under a line
 * for [note]. [slides] tells whoever draws the picture when the slider is being dragged. [canReset] is false while the
 * crop is the default.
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
    note: CropNote,
    slides: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    val zoom = geometry.zoomShare(state)
    // The buttons have no edges, so it is their glyphs and words that line up with the rest of the screen.
    val overhang = LocalDesignMetrics.current.let { (it.touchTarget - it.iconSize) / 2 }
    Column(modifier.fillMaxWidth().padding(horizontal = screenGutter - overhang)) {
        NoteLine(note, Modifier.padding(horizontal = overhang))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GhostIconButton(
                icon = DesignIcons.Minus,
                contentDescription = "Zoom out",
                onClick = { onCropChange(geometry.zoomBy(state, 1 / ZOOM_STEP)) },
                enabled = enabled && zoom > 0f,
            )
            DesignSlider(
                value = zoom,
                onValueChange = { onCropChange(geometry.withZoomShare(state, it)) },
                modifier = Modifier.weight(1f),
                enabled = enabled && geometry.canZoom,
                contentDescription = "Zoom",
                stateDescription = zoomLabel(state),
                interactionSource = slides,
            )
            GhostIconButton(
                icon = DesignIcons.Plus,
                contentDescription = "Zoom in",
                onClick = { onCropChange(geometry.zoomBy(state, ZOOM_STEP)) },
                enabled = enabled && zoom < 1f && geometry.canZoom,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ToolButton("Rotate", onRotate, enabled = enabled, icon = FramerIcons.Rotate)
            ToolButton("Reset", onReset, enabled = enabled && canReset)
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
