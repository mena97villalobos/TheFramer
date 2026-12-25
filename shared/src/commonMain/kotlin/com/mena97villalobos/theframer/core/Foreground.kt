package com.mena97villalobos.theframer.core

import androidx.compose.runtime.Composable

/**
 * Runs [onForeground] when this enters the composition while the app is on screen, and each time the app comes back to
 * the screen after that.
 */
@Composable
internal expect fun OnForeground(onForeground: () -> Unit)
