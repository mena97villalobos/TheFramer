package com.mena97villalobos.theframer.tv

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.shownTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the last look at a TV that is not connected found. [Asleep] is what the TV calls standby. It can be sent to all
 * the same, and Frames of 2025 are reported to say standby while they show art.
 */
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
        .map { it.toLinkStatus() }
        .stateIn(scope, SharingStarted.Eagerly, controller.state.value.toLinkStatus())

    override fun check() = controller.check()

    override fun connectToLastTv() = controller.connectToLast(ConnectMode.Quiet)

    override suspend fun deliver(image: ExportedImage, onStep: (TvStep) -> Unit): TvOutcome = when {
        platform.tokens.lastTv() == null -> TvOutcome.NoTv

        !platform.localNetworkGranted -> TvOutcome.Failed(LOCAL_NETWORK_NEEDED, onTv = false)

        else -> coroutineScope {
            val waits = launch {
                controller.state.collect { state ->
                    (state.connection as? ConnectionState.Connecting)?.let { onStep(TvStep.Connecting(it.needsAllow)) }
                }
            }
            try {
                // The TV may be busy with something else first, such as the thumbnails of its screen.
                val connected = controller.state.value.connection is ConnectionState.Connected
                onStep(if (connected) TvStep.Sending(null) else TvStep.Connecting(needsAllow = false))
                controller.pictures.deliver(image.toOutgoing(), onStep)
            } finally {
                waits.cancel()
            }
        }
    }
}

private fun ExportedImage.toOutgoing() = OutgoingPicture(path, credit?.title?.let(::shownTitle), credit?.artist)
