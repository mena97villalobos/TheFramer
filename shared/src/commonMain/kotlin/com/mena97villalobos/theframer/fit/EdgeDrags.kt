package com.mena97villalobos.theframer.fit

import androidx.compose.ui.Modifier

/** Keeps a drag that starts at the edge of the screen for the app, where the phone would take it for "back". */
internal expect fun Modifier.keepsEdgeDrags(): Modifier
