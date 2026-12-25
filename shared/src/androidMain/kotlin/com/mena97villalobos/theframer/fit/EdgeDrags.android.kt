package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier

internal actual fun Modifier.keepsEdgeDrags(): Modifier = systemGestureExclusion()
