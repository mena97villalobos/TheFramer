package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.TvDeviceInfo

/** Everything the TV screen shows. */
internal data class TvUiState(
    val developerOptionsAvailable: Boolean = false,
    val plainConnection: Boolean = false,
    val hostInput: String = "",
    val discovery: DiscoveryState = DiscoveryState.Idle,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val send: SendState = SendState.Idle,
)

/** A TV found by SSDP, with its REST info when it answered. */
internal data class DiscoveredTv(val host: String, val info: TvDeviceInfo?)

/** SSDP search progress. */
internal sealed interface DiscoveryState {
    /** Not searched yet. */
    data object Idle : DiscoveryState

    /** Searching (about 3 s, plus device info). */
    data object Searching : DiscoveryState

    /** The search finished; [tvs] may be empty. */
    data class Done(val tvs: List<DiscoveredTv>) : DiscoveryState

    /** The search could not run (no Wi-Fi, for example). */
    data class Failed(val message: String) : DiscoveryState
}

/** Where the connection to one TV stands. */
internal sealed interface ConnectionState {
    /** No TV connected. */
    data object Disconnected : ConnectionState

    /** Reading the TV's device info over REST. */
    data class Reaching(val host: String) : ConnectionState

    /** Pairing on the remote channel; [needsAllow] when no token is stored and the TV will show its prompt. */
    data class Pairing(val host: String, val needsAllow: Boolean) : ConnectionState

    /** The art channel is open. */
    data class Connected(
        val host: String,
        val info: TvDeviceInfo,
        val apiVersion: String?,
        val artMode: String?,
    ) : ConnectionState

    /** Connecting failed with a readable [message]. */
    data class Failed(val host: String, val message: String) : ConnectionState
}

/** Sending the picture and showing it. */
internal sealed interface SendState {
    /** Nothing sent yet. */
    data object Idle : SendState

    /** Uploading; [fraction] is null while waiting for the TV. */
    data class Uploading(val step: SendStep, val fraction: Float?) : SendState

    /** The TV stored the picture as [contentId]. */
    data class Uploaded(val contentId: String) : SendState

    /** `select_image` sent; waiting briefly for an answer. */
    data class Selecting(val contentId: String) : SendState

    /** Shown; [confirmed] is false when the TV did not answer (some never do). */
    data class Shown(val contentId: String, val confirmed: Boolean) : SendState

    /** Failed with a readable [message]; [contentId] is set when the upload worked but showing it did not. */
    data class Failed(val message: String, val contentId: String?) : SendState
}

/** The steps the progress display walks through. */
internal enum class SendStep { Preparing, Transferring, Confirming, Showing }
