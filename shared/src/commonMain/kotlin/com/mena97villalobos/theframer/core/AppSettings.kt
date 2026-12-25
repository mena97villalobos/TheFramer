package com.mena97villalobos.theframer.core

import androidx.compose.runtime.Composable

/** Returns a function that opens this app's page in the phone's settings, where a refused permission can be allowed. */
@Composable
internal expect fun rememberOpenAppSettings(): () -> Unit
