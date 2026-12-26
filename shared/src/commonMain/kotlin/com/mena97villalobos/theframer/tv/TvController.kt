package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.TvDeviceInfo
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import com.mena97villalobos.theframer.tv.protocol.TvMatColour
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Production endpoints (wss 8002, http 8001), or plain ws/http on the same ports for the developer toggle. */
internal fun defaultEndpoint(host: String, plain: Boolean): TvEndpoint =
    if (plain) TvEndpoint(host, tls = false) else TvEndpoint(host)

/** The power state of a TV that is off. 2025 Frames are reported to say it while they show art, too. */
private const val POWER_STANDBY = "standby"

/**
 * The app's TV: connecting to it, and the one connection the other TV controllers share. All work runs in [scope].
 * [endpointFor] lets tests point it at a fake TV's ports; [onMatColours] hears what colours the TV's mats have.
 */
internal class TvController(
    private val platform: TvPlatform,
    private val scope: CoroutineScope,
    onMatColours: (List<TvMatColour>) -> Unit = {},
    endpointFor: (host: String, plain: Boolean) -> TvEndpoint = ::defaultEndpoint,
) {
    private val mutableState = MutableStateFlow(initialState(platform))
    private val connector = TvConnector(platform, endpointFor)
    private val keeper = TvConnectionKeeper(connector, platform, scope, ::onConnection)
    private val log = TvSendLog(platform.sends)
    private val desk = TvLibraryDesk(keeper, log, scope, platform::dayLabel)
    private var connecting: Job? = null
    private var looking: Job? = null

    /** Looking for a TV to connect to. */
    val finder = TvFinder(connector, scope, startHost = mutableState.value.last?.host.orEmpty())

    /** Puts pictures on the TV, each one once. */
    val pictures = TvPictureSender(keeper, platform, log)

    /** Whether the TV shows art, and which picture. */
    val artMode = TvArtModeController(keeper, scope)

    /** The pictures in My Photos. */
    val library = TvLibraryController(keeper, desk, log, scope, onShown = artMode::load)

    /** The slideshow settings. */
    val slideshow = TvSlideshowController(keeper, scope)

    /** How the TV shows art, and when it stops. */
    val look = TvLookController(keeper, scope)

    /** The TV's own mats and photo filters. */
    val mats = TvMatController(keeper, desk, scope, onMatColours)

    /** Sending several kept exports at once. */
    val batch = TvBatchSendController(keeper, pictures, platform, scope) { library.refresh() }

    /** What there is to forget about one TV. */
    private val resets = listOf(library::reset, slideshow::reset, artMode::reset, look::reset, mats::reset)

    /** The connection, and the TV it is to. */
    val state: StateFlow<TvUiState> = mutableState.asStateFlow()

    /** The developer toggle changed; ignored in release builds. */
    fun onPlainConnection(enabled: Boolean) =
        mutableState.update { it.copy(plainConnection = enabled && platform.isDebugBuild) }

    /** Connects to the TV at [host], pairing with it if needed: the user asked for that one. */
    fun connect(host: String) {
        val target = TvTarget(host.trim(), mutableState.value.plainConnection)
        if (target.host.isEmpty() || connecting?.isActive == true) return
        finder.onHostInput(target.host)
        connecting = scope.launch { keeper.open(target, ConnectMode.Asked) }
    }

    /**
     * Connects to the TV used last, unless it is connected and answering. [ConnectMode.Quiet] does nothing where the
     * app may not act by itself, and stops when the TV would ask for Allow.
     */
    fun connectToLast(mode: ConnectMode) {
        if (connecting?.isActive == true) return
        val allowed = mode == ConnectMode.Asked || reachableAlone() != null
        if (allowed) connecting = scope.launch { keeper.withSession(mode) { } }
    }

    /**
     * Gives up connecting, whoever asked for it: behind a closed sheet, a send may be what waits for the TV. What was
     * half open is closed.
     */
    fun cancelConnect() {
        connecting?.cancel()
        keeper.callOff()
    }

    /** Looks whether the TV used last is there, without pairing or a prompt. The answer is [TvUiState.presence]. */
    fun check() {
        val last = reachableAlone()
        if (last == null || looking?.isActive == true || connecting?.isActive == true) return
        val connected = mutableState.value.connection is ConnectionState.Connected
        if (!connected) mutableState.update { it.copy(presence = TvPresence.Checking) }
        looking = scope.launch {
            // An open connection answers for itself, and is dropped here when it turns out to be dead.
            val alive = connected && keeper.withSession { }?.isSuccess == true
            if (!alive) {
                val info = connector.look(last)
                info?.name?.takeIf { it != last.name }?.let { platform.tokens.rememberTv(last.copy(name = it)) }
                mutableState.update { it.seen(info).copy(last = platform.tokens.lastTv()) }
            }
        }
    }

    /** The user refused local network access (Android 17), so the TV cannot be reached. */
    fun onLocalNetworkDenied() = mutableState.update {
        val host = it.last?.host.orEmpty()
        val state = ConnectionState.Failed(host, ConnectProblem.Other, LOCAL_NETWORK_NEEDED, ConnectMode.Asked)
        it.copy(connection = state)
    }

    /** Reads everything the TV's screen shows, one after the other: the pictures first. */
    fun refresh() {
        library.refresh()
        artMode.load()
        slideshow.load()
        mats.load()
    }

    /** Deletes the pairing with the TV used last and disconnects. */
    fun forget() {
        connecting?.cancel()
        looking?.cancel()
        batch.cancel()
        scope.launch {
            keeper.disconnect()
            platform.tokens.lastTv()?.let { platform.tokens.forget(it.tvKey, it.host) }
            resets.forEach { it() }
            finder.reset()
            mutableState.update { it.copy(last = null, presence = TvPresence.Unknown) }
        }
    }

    /** Closes the connection and the HTTP client; call when the app is done. */
    suspend fun close() {
        keeper.disconnect()
        connector.close()
    }

    private fun onConnection(connection: ConnectionState) {
        val before = mutableState.value.last?.tvKey
        val now = (connection as? ConnectionState.Connected)?.tv
        // What is on screen stays through a dropped connection, but not when another TV takes its place.
        if (now != null && before != null && now.tvKey != before) resets.forEach { it() }
        if (connection is ConnectionState.Connected) artMode.onConnected(connection.artMode)
        mutableState.update {
            it.copy(
                connection = connection,
                last = platform.tokens.lastTv(),
                presence = connection.presence(it.presence),
            )
        }
    }

    /** The TV used last, when the app may look for it without being asked. */
    private fun reachableAlone(): RememberedTv? = platform.tokens.lastTv()?.takeIf {
        platform.mayReachAlone(it) && (!platform.isDebugBuild || mutableState.value.plainConnection)
    }
}

private fun initialState(platform: TvPlatform): TvUiState {
    val last = platform.tokens.lastTv()
    return TvUiState(
        developerOptionsAvailable = platform.isDebugBuild,
        plainConnection = platform.isDebugBuild && last?.plain == true,
        last = last,
    )
}

/** Whether the TV was not where it used to be. */
private val ConnectProblem.meansAway: Boolean
    get() = this == ConnectProblem.NotFound || this == ConnectProblem.Moved

/** What this state says about whether the TV is there; [before] when it says nothing. */
private fun ConnectionState.presence(before: TvPresence): TvPresence = when {
    this is ConnectionState.Connected -> TvPresence.Awake
    this is ConnectionState.Dropped -> TvPresence.Unknown
    this is ConnectionState.Failed && problem.meansAway -> TvPresence.NotFound
    else -> before
}

/** This state after a look at the TV, which gave [info]. A TV that is there again is not "not found" any more. */
private fun TvUiState.seen(info: TvDeviceInfo?): TvUiState {
    val outdated = info != null && (connection as? ConnectionState.Failed)?.problem?.meansAway == true
    return copy(
        presence = info.toPresence(),
        connection = if (outdated) ConnectionState.Disconnected else connection,
    )
}

private fun TvDeviceInfo?.toPresence(): TvPresence = when {
    this == null -> TvPresence.NotFound
    powerState.equals(POWER_STANDBY, ignoreCase = true) -> TvPresence.Asleep
    else -> TvPresence.Awake
}
