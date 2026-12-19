package com.mena97villalobos.theframer.tv

import androidx.compose.runtime.Composable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.ui.PlaceholderScreen

/** Find and pair the Frame, then upload [image] to art mode and show it. */
@Composable
fun TvScreen(image: ExportedImage?, onBack: () -> Unit) {
    PlaceholderScreen(title = "TV connection", body = "Pairing and sending come next.", onBack = onBack)
}
