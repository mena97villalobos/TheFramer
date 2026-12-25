package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.SelectOutcome
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import com.mena97villalobos.theframer.tv.protocol.UploadProgress
import com.mena97villalobos.theframer.tv.protocol.describeTvErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The connected TV: its address, storage key, open art channel and art API version. */
private class Connection(val host: String, val tvKey: String, val session: ArtSession, val apiVersion: String?)

/** The open art channel for the library, slideshow and batch controllers, one piece of work at a time. */
internal interface TvSessionAccess {
    /**
     * Runs [block] on the open channel while no other work uses it. Null when no TV is connected; a failure comes
     * back as a failed result, after the connection is dropped if it was lost.
     */
    suspend fun <T> withSession(block: suspend (session: ArtSession, apiVersion: String?) -> T): Result<T>?
}

/** Production endpoints (wss 8002, http 8001), or plain ws/http on the same ports for the developer toggle. */
internal fun defaultEndpoint(host: String, plain: Boolean): TvEndpoint =
    if (plain) TvEndpoint(host, tls = false) else TvEndpoint(host)

/**
 * Drives the TV screen: discovery, pairing, upload, select and forget. All work runs in [scope]. [endpointFor] lets
 * tests point the controller at a fake TV's ports.
 */
internal class TvController(
    private val platform: TvPlatform,
    private val scope: CoroutineScope,
    private val endpointFor: (host: String, plain: Boolean) -> TvEndpoint = ::defaultEndpoint,
) {
    private val client = platform.newClient()
    private val mutableState = MutableStateFlow(initialState(platform))
    private val sessionLock = Mutex()
    private var connection: Connection? = null

    /** Connecting, sending or showing: the last one started, for callers that wait until it is over. */
    var work: Job? = null
        private set

    /** The open channel, shared with the other TV controllers. */
    val access = object : TvSessionAccess {
        override suspend fun <T> withSession(
            block: suspend (session: ArtSession, apiVersion: String?) -> T,
        ): Result<T>? {
            val current = connection ?: return null
            val result = sessionLock.withLock { runCatchingTv { block(current.session, current.apiVersion) } }
            result.exceptionOrNull()?.let { dropIfLost(it, current) }
            return result
        }
    }

    /** The pictures in My Photos. */
    val library = TvLibraryController(access, scope)

    /** The slideshow settings. */
    val slideshow = TvSlideshowController(access, scope)

    /** Sending several kept exports at once. */
    val batch = TvBatchSendController(access, platform, scope) { library.refresh() }

    /** The screen state. */
    val state: StateFlow<TvUiState> = mutableState.asStateFlow()

    /** The manual address field changed. */
    fun onHostInput(value: String) {
        mutableState.update { it.copy(hostInput = value.trim()) }
    }

    /** The developer toggle changed; ignored in release builds. */
    fun onPlainConnection(enabled: Boolean) {
        mutableState.update { it.copy(plainConnection = enabled && platform.isDebugBuild) }
    }

    /** The user refused local network access (Android 17), so neither search nor connect can work. */
    fun onLocalNetworkDenied(host: String? = null) {
        val message = "TheFramer needs permission to reach devices on your local network to talk to the TV. " +
            "Allow it when asked, or in Settings > Apps > TheFramer > Permissions."
        mutableState.update { state ->
            if (host.isNullOrBlank()) {
                state.copy(discovery = DiscoveryState.Failed(message))
            } else {
                state.copy(connection = ConnectionState.Failed(host, message))
            }
        }
    }

    /** Runs an SSDP search, then asks each TV found for its device info. */
    fun search() {
        if (mutableState.value.discovery == DiscoveryState.Searching) return
        mutableState.update { it.copy(discovery = DiscoveryState.Searching) }
        scope.launch {
            val result = try {
                val hosts = platform.discoverHosts()
                val tvs = hosts.map { host ->
                    async { DiscoveredTv(host, runCatchingTv { client.deviceInfo(TvEndpoint(host)) }.getOrNull()) }
                }.awaitAll()
                DiscoveryState.Done(tvs)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                DiscoveryState.Failed("Searching the network failed. Check that the phone is on the TV's Wi-Fi.")
            }
            mutableState.update { it.copy(discovery = result) }
        }
    }

    /** Connects to [host] (or the address field): device info, pairing, art channel, status. */
    fun connect(host: String = mutableState.value.hostInput) {
        val target = host.trim()
        if (target.isEmpty() || work?.isActive == true) return
        mutableState.update { it.copy(hostInput = target, send = SendState.Idle) }
        work = scope.launch {
            connection.also { connection = null }?.closeSession()
            onConnectionChanged(connected = false)
            val result = runCatchingTv { openConnection(target) }
            result.exceptionOrNull()?.let { error ->
                logTvFailure("Connecting to the TV failed", error)
                mutableState.update { it.copy(connection = ConnectionState.Failed(target, error.userMessage())) }
            }
        }
    }

    private suspend fun openConnection(host: String) {
        val plain = mutableState.value.plainConnection
        val endpoint = endpointFor(host, plain)
        mutableState.setConnection(ConnectionState.Reaching(host))
        val info = client.deviceInfo(endpoint)
        val tvKey = info.id?.takeIf { it.isNotBlank() } ?: host
        val stored = platform.tokens.token(tvKey)
        mutableState.setConnection(ConnectionState.Pairing(host, needsAllow = stored == null))
        val token = client.pair(endpoint, stored)
        val (session, usedToken) = try {
            client.openArt(endpoint, token) to token
        } catch (_: FrameTvException.TokenRejected) {
            // The stored pairing went stale (TVs forget tokens after a long power-off): pair once more from scratch.
            platform.tokens.forget(tvKey, host)
            mutableState.setConnection(ConnectionState.Pairing(host, needsAllow = true))
            val fresh = client.pair(endpoint, null)
            client.openArt(endpoint, fresh) to fresh
        }
        usedToken?.let { platform.tokens.saveToken(tvKey, it) }
        platform.tokens.rememberTv(RememberedTv(host, plain, tvKey))
        val apiVersion = runCatchingTv { session.apiVersion() }.getOrNull()
        val artMode = runCatchingTv { session.artModeStatus() }.getOrNull()
        connection = Connection(host, tvKey, session, apiVersion)
        mutableState.setConnection(ConnectionState.Connected(host, info, apiVersion, artMode))
        onConnectionChanged(connected = true)
    }

    /** Uploads [image] to the connected TV. */
    fun send(image: ExportedImage) {
        val current = connection ?: return
        if (work?.isActive == true) return
        work = scope.launch {
            mutableState.setSend(SendState.Uploading(SendStep.Preparing, null))
            val result = sessionLock.withLock {
                runCatchingTv {
                    val bytes = platform.readImage(image.path)
                    current.session.upload(bytes, platform.imageDateNow()) { mutableState.setSend(it.toSendState()) }
                }
            }
            if (result.isSuccess) library.refresh()
            mutableState.setSend(
                result.fold(
                    onSuccess = { SendState.Uploaded(it) },
                    onFailure = {
                        logTvFailure("Sending the picture failed", it)
                        SendState.Failed(it.userMessage(), contentId = null)
                    },
                ),
            )
            result.exceptionOrNull()?.let { dropIfLost(it, current) }
        }
    }

    /** Shows the uploaded picture now. */
    fun showNow() {
        val current = connection
        val contentId = when (val send = mutableState.value.send) {
            is SendState.Uploaded -> send.contentId
            is SendState.Failed -> send.contentId
            else -> null
        }
        if (current == null || contentId == null || work?.isActive == true) return
        work = scope.launch {
            mutableState.setSend(SendState.Selecting(contentId))
            val result = sessionLock.withLock { runCatchingTv { current.session.select(contentId) } }
            mutableState.setSend(
                result.fold(
                    onSuccess = { SendState.Shown(contentId, confirmed = it == SelectOutcome.Confirmed) },
                    onFailure = {
                        logTvFailure("Showing the picture failed", it)
                        SendState.Failed(it.userMessage(), contentId)
                    },
                ),
            )
            result.exceptionOrNull()?.let { dropIfLost(it, current) }
        }
    }

    /** Deletes the stored pairing for the current (or last) TV and disconnects. */
    fun forget() {
        val state = mutableState.value
        val host = connection?.host ?: state.connection.host() ?: state.hostInput
        val last = platform.tokens.lastTv()?.takeIf { it.host == host }
        val tvKey = connection?.tvKey ?: last?.tvKey ?: host
        work?.cancel()
        scope.launch {
            connection.also { connection = null }?.closeSession()
            platform.tokens.forget(tvKey, host)
            mutableState.update { it.copy(connection = ConnectionState.Disconnected, send = SendState.Idle) }
            onConnectionChanged(connected = false)
        }
    }

    /** Closes the art channel and the HTTP client; call when the screen leaves. */
    suspend fun close() {
        connection.also { connection = null }?.closeSession()
        client.close()
    }

    /** After a dropped connection, go back to the connect section instead of a dead "Connected" state. */
    private fun dropIfLost(error: Throwable, lost: Connection) {
        if (error !is FrameTvException.ConnectionLost || connection !== lost) return
        connection = null
        logTvFailure("The TV connection dropped", error)
        mutableState.setConnection(ConnectionState.Failed(lost.host, error.userMessage()))
        onConnectionChanged(connected = false)
        scope.launch { lost.closeSession() }
    }
}

/** Loads the library, slideshow and exports when a TV connects; clears them when it goes. */
private fun TvController.onConnectionChanged(connected: Boolean) {
    if (connected) {
        library.refresh()
        slideshow.load()
        batch.loadExports()
    } else {
        library.reset()
        slideshow.reset()
    }
}

private suspend fun Connection.closeSession() = withContext(NonCancellable) { session.close() }

private fun initialState(platform: TvPlatform): TvUiState {
    val last = platform.tokens.lastTv()
    return TvUiState(
        developerOptionsAvailable = platform.isDebugBuild,
        plainConnection = platform.isDebugBuild && last?.plain == true,
        hostInput = last?.host.orEmpty(),
    )
}

private fun MutableStateFlow<TvUiState>.setConnection(value: ConnectionState) = update { it.copy(connection = value) }

private fun MutableStateFlow<TvUiState>.setSend(value: SendState) = update { it.copy(send = value) }

private fun ConnectionState.host(): String? = when (this) {
    is ConnectionState.Reaching -> host
    is ConnectionState.Pairing -> host
    is ConnectionState.Connected -> host
    is ConnectionState.Failed -> host
    ConnectionState.Disconnected -> null
}

private fun UploadProgress.toSendState(): SendState.Uploading = when (this) {
    UploadProgress.Requesting -> SendState.Uploading(SendStep.Preparing, null)

    is UploadProgress.Transferring ->
        SendState.Uploading(SendStep.Transferring, if (total > 0) sent.toFloat() / total else 0f)

    UploadProgress.Confirming -> SendState.Uploading(SendStep.Confirming, 1f)
}

/** Like runCatching, but lets cancellation through. */
internal inline fun <T> runCatchingTv(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** A sentence for the user. Never includes URLs or tokens. */
internal fun Throwable.userMessage(): String = when (this) {
    is FrameTvException.Unreachable ->
        "Could not reach the TV. Check the address, that the TV is on, and that the phone is on the same Wi-Fi."

    is FrameTvException.PairingTimedOut ->
        "The TV did not allow the connection. Connect again and press Allow on the TV within 30 seconds."

    is FrameTvException.PairingDenied -> "The TV refused the connection. Connect again and press Allow this time."

    is FrameTvException.TokenRejected ->
        "The TV rejected the pairing. Use \"Forget this TV\", then connect again and press Allow."

    is FrameTvException.NotReady -> "The TV's art service did not answer. Turn the TV on, wait a minute and retry."

    is FrameTvException.NoReply -> "The TV stopped answering. Try again; if it repeats, restart the TV."

    is FrameTvException.TvError -> "The TV refused: ${describeTvErrorCode(code)}."

    is FrameTvException.ConnectionLost -> "The connection to the TV dropped. Connect again."

    is FrameTvException.TransferFailed -> "A transfer between the phone and the TV failed midway. Try again."

    is FrameTvException.Protocol -> "The TV answered in a way this app does not understand."

    else -> "Something went wrong reading the picture or talking to the TV."
}
