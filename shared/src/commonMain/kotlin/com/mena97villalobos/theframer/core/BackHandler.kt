package com.mena97villalobos.theframer.core

import androidx.compose.runtime.Composable

/** System back for the app's own navigation. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
