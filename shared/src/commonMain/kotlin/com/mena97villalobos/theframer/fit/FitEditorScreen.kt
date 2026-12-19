package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Composable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.ui.PlaceholderScreen

/** Crop, pan and zoom [source] to the Frame's 16:9 panel and export a 3840 x 2160 JPEG. */
@Composable
fun FitEditorScreen(source: ImageSource, onBack: () -> Unit, onSendToTv: (ExportedImage) -> Unit) {
    PlaceholderScreen(title = "Fit to Frame", body = "The editor comes next.", onBack = onBack)
}
