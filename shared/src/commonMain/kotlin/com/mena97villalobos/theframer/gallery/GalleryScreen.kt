package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.Composable
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.ui.PlaceholderScreen

/** Browse public-domain paintings; [onPick] opens the chosen one in the fit editor. */
@Composable
fun GalleryScreen(onBack: () -> Unit, onPick: (ImageSource) -> Unit) {
    PlaceholderScreen(title = "Famous paintings", body = "The gallery comes next.", onBack = onBack)
}
