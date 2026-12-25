package com.mena97villalobos.theframer.core

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

// ON_START and not ON_RESUME: closing a permission dialog over the app is not coming back to it.
@Composable
internal actual fun OnForeground(onForeground: () -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_START, onEvent = onForeground)
}
