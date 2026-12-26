package com.mena97villalobos.theframer.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect

/** System back for the app's own navigation. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** The same, but for a swipe that starts in [area] of the screen, if any: that one was a drag of what is there. */
@Composable
internal expect fun BackHandlerOutside(area: () -> Rect?, enabled: Boolean, onBack: () -> Unit)
