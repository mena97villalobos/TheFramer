package com.mena97villalobos.theframer.tv

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the last look at a TV that is not connected found. */
enum class TvPresence { Unknown, Checking, Awake, Asleep, NotFound }

/** Where the app stands with the TV, for the screens that only need a line about it. */
sealed interface TvLinkStatus {
    /** No TV was ever connected, or it was forgotten. */
    data object None : TvLinkStatus

    /**
     * [name] was connected before but is not now: [presence] is what [TvLink.check] last found, and [problem] says why
     * the last try to connect failed, when there was one.
     */
    data class Away(
        val name: String,
        val problem: String? = null,
        val presence: TvPresence = TvPresence.Unknown,
    ) : TvLinkStatus

    /** Reaching [name]; [needsAllow] when the TV is showing its Allow prompt. */
    data class Connecting(val name: String, val needsAllow: Boolean) : TvLinkStatus

    /** Connected to [name]. */
    data class Ready(val name: String) : TvLinkStatus
}

/** The step a picture is at on its way to the wall. */
sealed interface TvStep {
    /** Connecting first, because the TV was not connected; [needsAllow] when its Allow prompt is on screen. */
    data class Connecting(val needsAllow: Boolean) : TvStep

    /** Uploading; [fraction] is null while waiting for the TV. */
    data class Sending(val fraction: Float?) : TvStep

    /** Uploaded; asking the TV to show it. */
    data object Showing : TvStep
}

/** How it ended. */
sealed interface TvOutcome {
    /** The TV said it is showing the picture. */
    data object Shown : TvOutcome

    /** The TV has the picture and was asked to show it, but did not answer. */
    data object Unconfirmed : TvOutcome

    /** No TV was ever connected. */
    data object NoTv : TvOutcome

    /** Not delivered, or not shown when [onTv]; [message] is a sentence for the user. */
    data class Failed(val message: String, val onTv: Boolean) : TvOutcome
}

/** What screens other than the TV's own need from it: its state, and one call that gets a picture on the wall. */
@Stable
interface TvLink {
    /** Where the connection stands. */
    val status: StateFlow<TvLinkStatus>

    /**
     * Asks the TV used last whether it is there, over its plain device-info page: no pairing, no prompt, no search.
     * The answer comes through [status].
     */
    fun check() = Unit

    /** Connects to the TV used last, when there is one and nothing is going on already. */
    fun connectToLastTv()

    /**
     * Connects if needed, uploads [image] to My Photos and shows it, reporting each step to [onStep]. Cancelling the
     * caller stops the work. Never throws for a TV problem: that is a [TvOutcome]. Calling it again with the same
     * [ExportedImage.path] goes on where it stopped: a picture the TV already has is shown, not uploaded twice.
     */
    suspend fun deliver(image: ExportedImage, onStep: (TvStep) -> Unit): TvOutcome
}

/** [TvLink] on top of the app's [TvController]. */
internal class ControllerTvLink(
    private val controller: TvController,
    private val platform: TvPlatform,
    scope: CoroutineScope,
) : TvLink {
    override val status: StateFlow<TvLinkStatus> = controller.state
        .map { it.toLinkStatus(platform.tokens.lastTv()) }
        .stateIn(scope, SharingStarted.Eagerly, controller.state.value.toLinkStatus(platform.tokens.lastTv()))

    override fun connectToLastTv() {
        val last = platform.tokens.lastTv() ?: return
        if (controller.state.value.connection is ConnectionState.Connected) return
        controller.connect(last.host)
    }

    override suspend fun deliver(image: ExportedImage, onStep: (TvStep) -> Unit): TvOutcome = coroutineScope {
        val steps = launch { controller.state.collect { state -> state.toStep()?.let(onStep) } }
        try {
            connected() ?: uploaded(image) ?: shown()
        } catch (cancelled: CancellationException) {
            controller.work?.cancel()
            throw cancelled
        } finally {
            steps.cancel()
        }
    }

    /** Null once connected; otherwise why not. */
    private suspend fun connected(): TvOutcome? {
        controller.work?.join()
        if (controller.state.value.connection !is ConnectionState.Connected) {
            if (platform.tokens.lastTv() == null) return TvOutcome.NoTv
            connectToLastTv()
            controller.work?.join()
        }
        return when (val connection = controller.state.value.connection) {
            is ConnectionState.Connected -> null
            is ConnectionState.Failed -> TvOutcome.Failed(connection.message, onTv = false)
            else -> TvOutcome.NoTv
        }
    }

    /** Null once uploaded; otherwise why not. */
    private suspend fun uploaded(image: ExportedImage): TvOutcome? {
        controller.send(image)
        controller.work?.join()
        return (controller.state.value.send as? SendState.Failed)?.let { TvOutcome.Failed(it.message, onTv = false) }
    }

    private suspend fun shown(): TvOutcome {
        controller.showNow()
        controller.work?.join()
        return when (val send = controller.state.value.send) {
            is SendState.Shown -> if (send.confirmed) TvOutcome.Shown else TvOutcome.Unconfirmed
            is SendState.Failed -> TvOutcome.Failed(send.message, onTv = true)
            else -> TvOutcome.Unconfirmed
        }
    }
}

private fun TvUiState.toStep(): TvStep? = when (val now = connection) {
    is ConnectionState.Reaching -> TvStep.Connecting(needsAllow = false)

    is ConnectionState.Pairing -> TvStep.Connecting(now.needsAllow)

    else -> when (val sending = send) {
        is SendState.Uploading -> TvStep.Sending(sending.fraction)
        is SendState.Selecting -> TvStep.Showing
        else -> null
    }
}

private fun TvUiState.toLinkStatus(last: RememberedTv?): TvLinkStatus = when (val now = connection) {
    is ConnectionState.Connected -> TvLinkStatus.Ready(now.info.name ?: now.host)
    is ConnectionState.Reaching -> TvLinkStatus.Connecting(now.host, needsAllow = false)
    is ConnectionState.Pairing -> TvLinkStatus.Connecting(now.host, now.needsAllow)
    is ConnectionState.Failed -> TvLinkStatus.Away(now.host, now.message)
    ConnectionState.Disconnected -> last?.let { TvLinkStatus.Away(it.host) } ?: TvLinkStatus.None
}
