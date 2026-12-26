package com.mena97villalobos.theframer.core

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.flow.toList

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
internal actual fun BackHandlerOutside(area: () -> Rect?, enabled: Boolean, onBack: () -> Unit) {
    // Once it has closed the screen, a second Back while that fades out is for the one below.
    var isDone by remember { mutableStateOf(false) }
    PredictiveBackHandler(enabled && !isDone) { swipe ->
        // Where the finger was when the phone took the swipe for Back. A button sends none, or one that is nowhere.
        val start = swipe.toList().firstOrNull()
        val isDrag = area()?.run { start != null && start.touchX in left..right && start.touchY in top..bottom }
        if (isDrag != true) {
            isDone = true
            onBack()
        }
    }
}
