package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.TvDeviceInfo

/** The TV and the connection to it. */
internal data class TvUiState(
    val developerOptionsAvailable: Boolean = false,
    val plainConnection: Boolean = false,
    val connection: ConnectionState = ConnectionState.Disconnected,
    /** The TV used last; null when none ever was, or it was forgotten. */
    val last: RememberedTv? = null,
    /** What the last look at it found, while it is not connected. */
    val presence: TvPresence = TvPresence.Unknown,
)

/** What the app calls a TV that never said its name. */
internal const val UNNAMED_TV = "Your TV"

/** The name to show for this TV. */
internal val RememberedTv.displayName: String get() = name?.takeIf { it.isNotBlank() } ?: UNNAMED_TV

/** A TV found on the network, with its REST info when it answered. */
internal data class DiscoveredTv(val host: String, val info: TvDeviceInfo?)

/** Search progress. */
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

    /** Reaching the TV at [host], pairing and opening art mode; [needsAllow] while it waits for Allow on the TV. */
    data class Connecting(val host: String, val needsAllow: Boolean) : ConnectionState

    /** The art channel is open. */
    data class Connected(
        val tv: RememberedTv,
        val info: TvDeviceInfo,
        val apiVersion: String?,
        val artMode: String?,
    ) : ConnectionState

    /** Connecting failed: [problem] for what to offer, [message] in words, and whether the user asked for it. */
    data class Failed(
        val host: String,
        val problem: ConnectProblem,
        val message: String,
        val mode: ConnectMode,
    ) : ConnectionState

    /** The connection to [host] ended by itself. */
    data class Dropped(val host: String) : ConnectionState
}

/** Why connecting failed, as far as the screens tell it apart. */
internal enum class ConnectProblem { NotFound, Moved, NotPaired, Other }

/** The connection in the words of the other screens. */
internal fun TvUiState.toLinkStatus(): TvLinkStatus {
    val name = last?.displayName
    return when (val now = connection) {
        is ConnectionState.Connected -> TvLinkStatus.Ready(now.tv.displayName)

        is ConnectionState.Connecting -> TvLinkStatus.Connecting(name ?: UNNAMED_TV, now.needsAllow)

        is ConnectionState.Failed -> name?.let {
            // A try nobody asked for fails without a word.
            TvLinkStatus.Away(it, now.message.takeIf { now.mode == ConnectMode.Asked }, presence)
        }

        is ConnectionState.Dropped, ConnectionState.Disconnected -> name?.let {
            TvLinkStatus.Away(it, presence = presence)
        }
    } ?: TvLinkStatus.None
}
