package com.mena97villalobos.theframer.tv

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Connect screen shows: the TVs found so far, and the address typed by hand. */
internal data class TvFinderState(val hostInput: String = "", val discovery: DiscoveryState = DiscoveryState.Idle)

/** Looks for TVs on the network, and holds the address for the ones it does not find. */
internal class TvFinder(private val connector: TvConnector, private val scope: CoroutineScope, startHost: String) {
    private val mutableState = MutableStateFlow(TvFinderState(hostInput = startHost))

    /** The Connect screen's state. */
    val state: StateFlow<TvFinderState> = mutableState.asStateFlow()

    /** The address field changed. */
    fun onHostInput(value: String) = mutableState.update { it.copy(hostInput = value.trim()) }

    /** The user refused local network access (Android 17), so searching cannot work. */
    fun onLocalNetworkDenied() = mutableState.update {
        it.copy(discovery = DiscoveryState.Failed(LOCAL_NETWORK_NEEDED))
    }

    /** Searches the network for TVs. */
    fun search() {
        if (mutableState.value.discovery == DiscoveryState.Searching) return
        mutableState.update { it.copy(discovery = DiscoveryState.Searching) }
        scope.launch {
            val found = runCatchingTv { connector.search() }.fold(
                onSuccess = { DiscoveryState.Done(it) },
                onFailure = { DiscoveryState.Failed("The search did not work. Check that the phone is on Wi-Fi.") },
            )
            mutableState.update { it.copy(discovery = found) }
        }
    }

    /** Starts over, for another TV. */
    fun reset() {
        mutableState.value = TvFinderState()
    }
}
