package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.component.SelectableTile
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.fit.MarginColour
import com.mena97villalobos.theframer.fit.PaintSwatch
import com.mena97villalobos.theframer.fit.PaintSwatches
import com.mena97villalobos.theframer.fit.SWATCHES_OFF
import com.mena97villalobos.theframer.fit.SwatchGap
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.tv.protocol.TvMat
import com.mena97villalobos.theframer.tv.protocol.TvMats

private const val EFFECTS_IN_A_ROW = 2
private const val EFFECTS_IN_A_WIDE_ROW = 4

/** What the TV calls having no filter. */
private const val NO_FILTER = "none"

/** The TV's names for its mats, in words. One that is not here is shown as the TV writes it. */
private val MAT_NAMES = mapOf(
    "modernthin" to "Modern thin",
    "modern" to "Modern",
    "modernwide" to "Modern wide",
    "flexible" to "Flexible",
    "shadowbox" to "Shadow box",
    "panoramic" to "Panoramic",
    "triptych" to "Triptych",
    "mix" to "Mix",
    "squares" to "Squares",
)

private val FILTER_NAMES = mapOf(NO_FILTER to "No effect", "artdeco" to "Art Deco")

private fun String.asWritten() = replaceFirstChar { it.uppercase() }

internal fun matTypeName(type: String): String = MAT_NAMES[type] ?: type.asWritten()

internal fun matColourName(colour: String): String =
    MarginColour.entries.find { it.tvName == colour }?.label ?: colour.asWritten()

internal fun filterName(filter: String): String = FILTER_NAMES[filter.lowercase()] ?: filter.asWritten()

/** "Modern, Polar white". */
internal val TvMat?.label: String
    get() = if (this == null) "None" else "${matTypeName(type)}, ${matColourName(colour)}"

/** Choose the TV's own mat for [picture]; nothing is sent before the button is pressed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MatPage(picture: TvPicture, mats: TvMats, enabled: Boolean, onApply: (TvMat?) -> Unit) {
    // Null for the mat the picture has.
    var type by rememberSaveable(picture.contentId) { mutableStateOf(picture.mat?.type) }
    var colour by rememberSaveable(picture.contentId) {
        mutableStateOf(picture.mat?.colour ?: mats.colours.first().name)
    }
    val chosen = type?.let { TvMat(it, colour) }
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionBlurb(
            "The TV puts it around the whole picture, also around a margin made in this app. " +
                "Not every mat fits every picture.",
            subdued = true,
        )
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        ) {
            (listOf(null) + mats.types).forEach { each ->
                SelectChip(
                    text = each?.let(::matTypeName) ?: "No mat",
                    selected = each == type,
                    onClick = { type = each },
                    role = Role.RadioButton,
                    enabled = enabled,
                )
            }
        }
        if (type != null) MatColours(mats, colour, enabled) { colour = it }
        SolidButton(
            text = if (chosen == null) "Take the mat away" else "Put it on the TV",
            onClick = { onApply(chosen) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled && chosen != picture.mat,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatColours(mats: TvMats, chosen: String, enabled: Boolean, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s8)) {
        SectionLabel("Colour: ${matColourName(chosen)}")
        PaintSwatches {
            FlowRow(
                modifier = Modifier.alpha(if (enabled) 1f else SWATCHES_OFF).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(SwatchGap),
                verticalArrangement = Arrangement.spacedBy(SwatchGap),
            ) {
                mats.colours.forEach { each ->
                    PaintSwatch(
                        color = Color(each.argb),
                        spoken = "${matColourName(each.name)} mat",
                        selected = each.name == chosen,
                        onChoose = { onChoose(each.name) },
                        enabled = enabled,
                    )
                }
            }
        }
    }
}

/** Choose one of the TV's photo filters: a tap puts it on the picture. [chosen] is the one this app put there last. */
@Composable
internal fun EffectPage(state: TvMatState, chosen: String?, enabled: Boolean, onChoose: (String) -> Unit) {
    val perRow = if (wideWindow) EFFECTS_IN_A_WIDE_ROW else EFFECTS_IN_A_ROW
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionBlurb(
            "The TV's own effects. The small pictures are the TV's examples. Tap one to put it on your picture.",
            subdued = true,
        )
        state.filters.chunked(perRow).forEach { row ->
            Row(
                Modifier.fillMaxWidth().alpha(if (enabled) 1f else AWAY_ALPHA),
                Arrangement.spacedBy(DesignSpace.s12),
            ) {
                row.forEach { filter ->
                    EffectTile(
                        name = filterName(filter),
                        preview = state.previews[filter],
                        previewsDone = state.previewsDone,
                        selected = filter == chosen,
                        onClick = { if (enabled) onChoose(filter) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun EffectTile(
    name: String,
    preview: ByteArray?,
    previewsDone: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
        SelectableTile(
            selected = selected,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT),
            onClickLabel = "Put it on the picture",
        ) {
            BytesPicture("effect:$name", preview, previewsDone, name, Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT))
        }
        // The tile says it itself.
        BasicText(name, Modifier.clearAndSetSemantics { }, style = sansStyle(DesignTypeScale.body, FontWeight.Medium))
    }
}
