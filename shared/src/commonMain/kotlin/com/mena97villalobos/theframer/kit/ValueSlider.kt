package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.input.DesignSlider
import com.mena97villalobos.designsystem.theme.LocalDesignColors

/**
 * The design system's slider with a track that can be seen. Its own colour for the way still to go differs from the
 * screen by 1.05:1; the edge colour of controls, used here, by 3.2:1 in the light theme and 4.5:1 in the dark one.
 */
@Composable
internal fun ValueSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    contentDescription: String,
    stateDescription: String,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    step: Float = 0f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    DesignSlider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = valueRange,
        step = step,
        enabled = enabled,
        contentDescription = contentDescription,
        stateDescription = stateDescription,
        onValueChangeFinished = onValueChangeFinished,
        inactiveColor = LocalDesignColors.current.ControlBorder,
        interactionSource = interactionSource,
    )
}
