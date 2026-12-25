package com.mena97villalobos.theframer.tv

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Where the app stands with the TV, for the screens that only need a line about it. */
sealed interface TvLinkStatus {
    /** No TV was ever connected, or it was forgotten. */
    data object None : TvLinkStatus

    /** [name] was connected before but is not now; [problem] says why the last try failed, when there was one. */
    data class Away(val name: String, val problem: String? = null) : TvLinkStatus

    /** Reaching [name]; [needsAllow] when the TV is showing its Allow prompt. */
    data class Connecting(val name: String, val needsAllow: Boolean) : TvLinkStatus

    /** Connected to [name]. */
    data class Ready(val name: String) : TvLinkStatus
}

/** How one tap on "Send to TV" is going. */
sealed interface TvDelivery {
    /** Nothing was sent, or the last result was dismissed. */
    data object Idle : TvDelivery

    /** Connecting first, because the TV was not connected. */
    data object Connecting : TvDelivery

    /** Uploading; [fraction] is null while waiting for the TV. */
    data class Sending(val fraction: Float?) : TvDelivery

    /** Uploaded; asking the TV to show it. */
    data object Showing : TvDelivery

    /** On the TV. [confirmed] is false when the TV did not answer (some models never do). */
    data class Done(val confirmed: Boolean) : TvDelivery

    /** Not delivered, or not shown; [message] is a sentence for the user. */
    data class Failed(val message: String) : TvDelivery
}

/** What screens other than the TV's own need from it: its state, and one call that gets a picture on the wall. */
@Stable
interface TvLink {
    /** Where the connection stands. */
    val status: StateFlow<TvLinkStatus>

    /** How the last [sendAndShow] is going. */
    val delivery: StateFlow<TvDelivery>

    /** Connects to the TV used last, when there is one and nothing is going on already. */
    fun connectToLastTv()

    /** Connects if needed, uploads [image] to My Photos and shows it. Ignored while another delivery runs. */
    fun sendAndShow(image: ExportedImage)

    /** Forgets the last delivery's result. */
    fun dismissDelivery()
}

/** [TvLink] on top of the app's [TvController]. */
internal class ControllerTvLink(
    private val controller: TvController,
    private val platform: TvPlatform,
    private val scope: CoroutineScope,
) : TvLink {
    private val mutableDelivery = MutableStateFlow<TvDelivery>(TvDelivery.Idle)
    private var job: Job? = null

    override val delivery: StateFlow<TvDelivery> = mutableDelivery.asStateFlow()

    override val status: StateFlow<TvLinkStatus> = controller.state
        .map { it.toLinkStatus(platform.tokens.lastTv()) }
        .stateIn(scope, SharingStarted.Eagerly, controller.state.value.toLinkStatus(platform.tokens.lastTv()))

    override fun connectToLastTv() {
        val last = platform.tokens.lastTv() ?: return
        if (controller.state.value.connection is ConnectionState.Connected) return
        controller.connect(last.host)
    }

    override fun sendAndShow(image: ExportedImage) {
        if (job?.isActive == true) return
        job = scope.launch {
            val failure = connected() ?: uploaded(image) ?: shown()
            if (failure != null) mutableDelivery.value = TvDelivery.Failed(failure)
        }
    }

    override fun dismissDelivery() {
        if (job?.isActive != true) mutableDelivery.value = TvDelivery.Idle
    }

    /** Null once connected; otherwise why not. */
    private suspend fun connected(): String? {
        controller.work?.join()
        if (controller.state.value.connection !is ConnectionState.Connected) {
            mutableDelivery.value = TvDelivery.Connecting
            connectToLastTv()
            controller.work?.join()
        }
        return when (val connection = controller.state.value.connection) {
            is ConnectionState.Connected -> null
            is ConnectionState.Failed -> connection.message
            else -> "Connect to your TV first."
        }
    }

    /** Null once uploaded; otherwise why not. */
    private suspend fun uploaded(image: ExportedImage): String? {
        val progress = scope.launch {
            controller.state.collect { state ->
                (state.send as? SendState.Uploading)?.let {
                    mutableDelivery.value = TvDelivery.Sending(it.fraction)
                }
            }
        }
        mutableDelivery.value = TvDelivery.Sending(null)
        controller.send(image)
        controller.work?.join()
        progress.cancel()
        return (controller.state.value.send as? SendState.Failed)?.message
    }

    /** Null once the TV was asked to show it; otherwise why not. */
    private suspend fun shown(): String? {
        mutableDelivery.value = TvDelivery.Showing
        controller.showNow()
        controller.work?.join()
        return when (val send = controller.state.value.send) {
            is SendState.Shown -> null.also { mutableDelivery.value = TvDelivery.Done(send.confirmed) }
            is SendState.Failed -> send.message
            else -> "The TV saved the picture but did not show it."
        }
    }
}

private fun TvUiState.toLinkStatus(last: RememberedTv?): TvLinkStatus = when (val now = connection) {
    is ConnectionState.Connected -> TvLinkStatus.Ready(now.info.name ?: now.host)
    is ConnectionState.Reaching -> TvLinkStatus.Connecting(now.host, needsAllow = false)
    is ConnectionState.Pairing -> TvLinkStatus.Connecting(now.host, now.needsAllow)
    is ConnectionState.Failed -> TvLinkStatus.Away(now.host, now.message)
    ConnectionState.Disconnected -> last?.let { TvLinkStatus.Away(it.host) } ?: TvLinkStatus.None
}
