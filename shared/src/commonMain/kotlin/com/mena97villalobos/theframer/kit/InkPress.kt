package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

private const val PRESSED_ALPHA = 0.10f
private const val FOCUSED_ALPHA = 0.06f

/**
 * What a control shows while it is pressed or focused: a thin wash of [ink] over it. The design system leaves this to
 * the app, and Compose's own default is a 30 % black overlay made for debugging.
 */
internal data class InkPress(private val ink: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = InkPressNode(interactionSource, ink)
}

private class InkPressNode(private val source: InteractionSource, private val ink: Color) :
    Modifier.Node(),
    DrawModifierNode {
    private var presses = 0
    private var focuses = 0

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses--
                    is FocusInteraction.Focus -> focuses++
                    is FocusInteraction.Unfocus -> focuses--
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        when {
            presses > 0 -> drawRect(ink, alpha = PRESSED_ALPHA)
            focuses > 0 -> drawRect(ink, alpha = FOCUSED_ALPHA)
        }
    }
}
