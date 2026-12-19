package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Composable
import com.mena97villalobos.theframer.core.ImageSource

/** Returns a function that opens the system photo picker; [onPick] gets the chosen photo. */
@Composable
expect fun rememberPhotoPicker(onPick: (ImageSource) -> Unit): () -> Unit
