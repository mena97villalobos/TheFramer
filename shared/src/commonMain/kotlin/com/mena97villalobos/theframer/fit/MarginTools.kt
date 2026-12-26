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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.settings.ColorSwatch
import com.mena97villalobos.designsystem.theme.LightDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.readableOn
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.screenGutter
import kotlinx.coroutines.flow.first

/** The colours are drawn smaller than their touch target, with a gap that cuts the last one in two at 384 dp. */
private val SwatchSize = DesignSpace.s32
private val SwatchGap = DesignSpace.s18

/** How much of the colours shows while they are off: the swatches have no look for that. */
private const val OFF = 0.4f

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
 * was not chosen yet is as in the [last] one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarginTools(
    margin: FrameMargin?,
    last: FrameMargin,
    onMarginChange: (FrameMargin?) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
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
                    onChoose = { onMarginChange((margin ?: last).copy(width = width)) },
                    enabled = enabled,
                )
            }
        }
        MarginColours(
            chosen = margin?.colour,
            onChoose = { onMarginChange((margin ?: last).copy(colour = it)) },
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
    onChoose: (MarginColour) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDesignColors.current
    val metrics = LocalDesignMetrics.current
    val row = rememberScrollState()
    KeepInSight(chosen, row)
    CompositionLocalProvider(
        LocalDesignMetrics provides metrics.copy(swatchSize = SwatchSize),
        // The swatches' own outline is too faint for the four whites on a light page.
        LocalDesignColors provides colors.copy(CardBorder = colors.ControlBorder),
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else OFF)
                .keepsEdgeDrags()
                .horizontalScroll(row)
                .selectableGroup()
                .padding(horizontal = screenGutter)
                .height(metrics.touchTarget),
            horizontalArrangement = Arrangement.spacedBy(SwatchGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarginColour.entries.forEach { colour ->
                ColorSwatch(
                    color = colour.color,
                    // The light theme's inks in both themes: the colours of a margin do not turn with the theme.
                    checkInk = readableOn(colour.color, dark = LightDesignColors.Ink, light = LightDesignColors.Cream),
                    selected = colour == chosen,
                    contentDescription = "${colour.label} margin",
                    onClick = { if (enabled) onChoose(colour) },
                    modifier = Modifier.semantics { if (!enabled) disabled() },
                    sideGap = SwatchGap,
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
