package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Constraints
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.screenGutter
import kotlinx.coroutines.flow.first

/**
 * What of the picture shows inside a margin: all of it, or as much as makes the margin even all around. In between,
 * after a pinch, neither is chosen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FramingChoice(
    geometry: CropGeometry,
    state: CropState,
    onWhole: () -> Unit,
    onEven: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    WithNote(
        modifier = modifier,
        note = { SoftWarning("It may look soft on the TV.", isShown = geometry.isSoft(state)) },
    ) {
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            val isEven = geometry.fillsOpening(state)
            SelectChip(
                text = "Whole picture",
                selected = geometry.showsWhole(state) && !isEven,
                onClick = onWhole,
                role = Role.RadioButton,
                enabled = enabled,
            )
            SelectChip("Even margins", selected = isEven, onClick = onEven, role = Role.RadioButton, enabled = enabled)
        }
    }
}

/** [choice] with [note] beside it, or below it where that would be higher than the choice. */
@Composable
private fun WithNote(note: @Composable () -> Unit, modifier: Modifier = Modifier, choice: @Composable () -> Unit) {
    Layout(contents = listOf(choice, note), modifier = modifier.fillMaxWidth()) { (choices, notes), constraints ->
        val chosen = choices.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val gap = DesignSpace.s12.roundToPx()
        val room = constraints.maxWidth - chosen.width - gap
        val isBeside = room > 0 && notes.single().minIntrinsicHeight(room) <= chosen.height
        val said = notes.single().measure(Constraints(maxWidth = if (isBeside) room else constraints.maxWidth))
        layout(constraints.maxWidth, if (isBeside) chosen.height else chosen.height + said.height) {
            chosen.placeRelative(0, 0)
            if (isBeside) {
                said.placeRelative(chosen.width + gap, (chosen.height - said.height) / 2)
            } else {
                said.placeRelative(0, chosen.height)
            }
        }
    }
}

/**
 * The [margin] around the picture: how wide it is, and its colour. Tapping either one gives the picture a margin; what
 * was not chosen yet is as in the [last] one. [palette] says what the colours look like.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarginTools(
    margin: FrameMargin?,
    last: FrameMargin,
    palette: MarginPalette,
    onMarginChange: (FrameMargin?) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val start = margin ?: palette.current(last)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignSpace.s8)) {
        FlowRow(
            modifier = Modifier.padding(horizontal = screenGutter).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            SelectChip(
                text = "No margin",
                selected = margin == null,
                onClick = { onMarginChange(null) },
                role = Role.RadioButton,
                enabled = enabled,
            )
            MarginWidth.entries.forEach { width ->
                WidthChip(
                    width = width,
                    isChosen = margin?.width == width,
                    onChoose = { onMarginChange(start.copy(width = width)) },
                    enabled = enabled,
                )
            }
        }
        MarginColours(
            chosen = margin?.colour,
            palette = palette,
            onChoose = { onMarginChange(palette.current(start.copy(colour = it))) },
            enabled = enabled,
        )
    }
}

/** The chip for [width]. A screen reader hears "Thin margin": alone, the word on it does not say what is thin. */
@Composable
private fun WidthChip(width: MarginWidth, isChosen: Boolean, onChoose: () -> Unit, enabled: Boolean) {
    SelectChip(
        text = width.label,
        selected = isChosen,
        onClick = onChoose,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = "${width.label} margin"
            role = Role.RadioButton
            selected = isChosen
            if (enabled) onClick { onChoose().let { true } } else disabled()
        },
        role = Role.RadioButton,
        enabled = enabled,
    )
}

/**
 * All the colours in one row that scrolls sideways, from one edge of the screen to the other. One that is cut in two
 * at the edge says that there are more, and is where a finger goes to see them.
 */
@Composable
private fun MarginColours(
    chosen: MarginColour?,
    palette: MarginPalette,
    onChoose: (MarginColour) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val touchTarget = LocalDesignMetrics.current.touchTarget
    val row = rememberScrollState()
    KeepInSight(chosen, row)
    PaintSwatches {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else SWATCHES_OFF)
                .keepsEdgeDrags()
                .horizontalScroll(row)
                .selectableGroup()
                .padding(horizontal = screenGutter)
                .height(touchTarget),
            horizontalArrangement = Arrangement.spacedBy(SwatchGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarginColour.entries.forEach { colour ->
                PaintSwatch(
                    color = Color(palette.argbOf(colour)),
                    spoken = "${colour.label} margin",
                    selected = colour == chosen,
                    onChoose = { onChoose(colour) },
                    enabled = enabled,
                )
            }
        }
    }
}

/** Scrolls [row] as far as it takes to show the [chosen] colour whole: it may come from another picture, or day. */
@Composable
private fun KeepInSight(chosen: MarginColour?, row: ScrollState) {
    val gutter = screenGutter
    val density = LocalDensity.current
    LaunchedEffect(chosen, density) {
        if (chosen == null) return@LaunchedEffect
        val room = snapshotFlow { row.viewportSize }.first { it > 0 }
        with(density) {
            val start = ((SwatchSize + SwatchGap) * chosen.ordinal).roundToPx()
            val end = start + (gutter * 2 + SwatchSize).roundToPx()
            when {
                row.value > start -> row.animateScrollTo(start)
                row.value + room < end -> row.animateScrollTo(end - room)
            }
        }
    }
}
