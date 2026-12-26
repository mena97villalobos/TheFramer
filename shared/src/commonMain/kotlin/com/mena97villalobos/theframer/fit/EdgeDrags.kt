package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import com.mena97villalobos.designsystem.overlay.LocalOverlayHost
import com.mena97villalobos.theframer.core.BackHandlerOutside

/**
 * Keeps a drag that starts at the edge of the screen for the app, where the phone would take it for Back. Not while a
 * sheet lies over it: Back closes that one from anywhere.
 */
@Composable
internal fun Modifier.keepsEdgeDrags(): Modifier = if (isUnderASheet()) this else keptFromBack()

internal expect fun Modifier.keptFromBack(): Modifier

/**
 * A place that [keepsEdgeDrags], for a drag that must not close the screen. A phone keeps only so much of each edge for
 * an app, and takes a drag from the rest of a high place for Back all the same: that one does nothing, except on
 * Android 14 and 15, which do not say where it started. Any other Back is for [onBack].
 */
@Composable
internal fun EdgeDragArea(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(modifier.keepsEdgeDrags().onGloballyPositioned { place = it })
    BackHandlerOutside(
        area = { place?.takeIf { it.isAttached }?.reachedFromTheEdge() },
        enabled = !isUnderASheet(),
        onBack = onBack,
    )
}

/**
 * This place on the screen, and what lies between it and the left edge of the window: on a phone on its side that is
 * the strip with the camera, where a drag of the picture begins as well.
 */
private fun LayoutCoordinates.reachedFromTheEdge(): Rect {
    val corner = positionOnScreen()
    return Rect(
        left = corner.x - positionInWindow().x,
        top = corner.y,
        right = corner.x + size.width,
        bottom = corner.y + size.height,
    )
}

@Composable
@ReadOnlyComposable
private fun isUnderASheet(): Boolean = LocalOverlayHost.current?.entries.orEmpty().any { it.takesBack }
