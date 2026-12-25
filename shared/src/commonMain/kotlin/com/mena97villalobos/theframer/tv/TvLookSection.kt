package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.input.DesignSlider
import com.mena97villalobos.designsystem.theme.monoStyle
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.tv.protocol.ArtLookSetting
import com.mena97villalobos.theframer.tv.protocol.ArtLookValue
import kotlin.math.roundToInt

/** How bright and in what tone the TV shows art; nothing at all for a TV that has no such settings. */
@Composable
internal fun LookSection(state: TvLookState, look: TvLookController, enabled: Boolean) {
    if (state.settings.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
        SectionLabel("Art mode")
        SectionBlurb("Look at the TV while you move these. They change every picture it shows.", subdued = true)
        state.settings.forEach { (setting, value) ->
            LookSlider(
                name = when (setting) {
                    ArtLookSetting.Brightness -> "Brightness"
                    ArtLookSetting.ColourTone -> "Colour tone"
                },
                current = value,
                enabled = enabled,
                onMove = { look.move(setting, it) },
                onRelease = { look.apply(setting) },
            )
        }
        state.notice?.let { NoticeBanner(it) }
    }
}

@Composable
private fun LookSlider(
    name: String,
    current: ArtLookValue,
    enabled: Boolean,
    onMove: (Int) -> Unit,
    onRelease: () -> Unit,
) {
    Column {
        // The slider says both itself.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            BasicText(name, Modifier.weight(1f), style = sansStyle(DesignTypeScale.body, FontWeight.Medium))
            BasicText("${current.value}", style = monoStyle(DesignTypeScale.body))
        }
        DesignSlider(
            value = current.value.toFloat(),
            onValueChange = { onMove(it.roundToInt()) },
            valueRange = current.range.first.toFloat()..current.range.last.toFloat(),
            step = 1f,
            enabled = enabled,
            contentDescription = name,
            stateDescription = "${current.value}, from ${current.range.first} to ${current.range.last}",
            onValueChangeFinished = onRelease,
        )
    }
}
