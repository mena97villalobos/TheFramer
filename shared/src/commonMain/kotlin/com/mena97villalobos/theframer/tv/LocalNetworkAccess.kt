package com.mena97villalobos.theframer.tv

import androidx.compose.runtime.Composable

/**
 * Permission to reach devices on the local network. Android 17 blocks connections to LAN addresses (the TV, and
 * 10.0.2.2 on the emulator) until the user allows it; older versions always allow it.
 */
internal interface LocalNetworkAccess {
    /** True when connections to the local network are allowed right now. */
    val granted: Boolean

    /** Runs [block] once access is granted, asking the user first if needed; calls [onDenied] otherwise. */
    fun runWithAccess(onDenied: () -> Unit, block: () -> Unit)
}

/** The platform's local-network permission. */
@Composable
internal expect fun rememberLocalNetworkAccess(): LocalNetworkAccess
