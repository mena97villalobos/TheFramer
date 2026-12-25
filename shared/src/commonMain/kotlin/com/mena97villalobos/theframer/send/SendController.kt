package com.mena97villalobos.theframer.send

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.core.titleInSentence
import com.mena97villalobos.theframer.fit.catchingFailure
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A picture to put on the TV: its [title], a [preview] the image loader can show (a URL, a file or a picture) or an
 * [UncroppedPreview], and how to [prepare] the 3840 x 2160 file. [prepare] runs once; trying again uses the file it
 * made.
 */
class SendRequest(val title: String, val preview: Any?, val prepare: suspend () -> ExportedImage)

/** The copy at [url] of a picture nobody adjusted: all of it, to be shown with the crop it is sent with. */
data class UncroppedPreview(val url: String)

/** Where a send is. */
sealed interface SendStage {
    /** Getting the picture and cropping it. */
    data object Preparing : SendStage

    /** On its way: connecting, uploading or showing. */
    data class OnTheWay(val step: TvStep) : SendStage

    /** Over before it reached the TV: the picture could not be got ready. [reason] is a sentence for the user. */
    data class NotPrepared(val reason: String) : SendStage

    /** Over; [outcome] says how. */
    data class Ended(val outcome: TvOutcome) : SendStage
}

/** One send, as the sheet shows it. [open] is false when the user closed the sheet and the work goes on. */
data class SendProgress(val title: String, val preview: Any?, val stage: SendStage, val open: Boolean = true) {
    /** Whether the work is still going on. */
    val running: Boolean get() = stage is SendStage.Preparing || stage is SendStage.OnTheWay
}

/**
 * Puts pictures on the TV in one step: prepare, connect, upload, show. One at a time, for the whole app. [onSay] tells
 * the user one line over whatever screen is open, for what happens while the sheet is closed.
 */
@Stable
class SendController internal constructor(
    private val tv: TvLink,
    private val scope: CoroutineScope,
    private val onSay: (String) -> Unit = {},
) {
    private val mutableProgress = MutableStateFlow<SendProgress?>(null)
    private var job: Job? = null
    private var request: SendRequest? = null
    private var prepared: ExportedImage? = null

    /** The send that is running, or the last one until it is dismissed; null when there is none. */
    val progress: StateFlow<SendProgress?> = mutableProgress.asStateFlow()

    /** Sends [picture]. While another send runs, the user is told so and gets that one's sheet instead. */
    fun send(picture: SendRequest) {
        val current = mutableProgress.value
        if (current?.running == true) {
            open()
            onSay("Still sending ${titleInSentence(current.title)}. Try again when it is done.")
            return
        }
        request = picture
        prepared = null
        run()
    }

    /** Tries the last picture again, with the file it was made into: the TV shows that one, and gets it only once. */
    fun retry() {
        if (mutableProgress.value?.running != true) run()
    }

    /** Closes the sheet and sends the picture by itself as soon as a TV is connected. */
    fun sendOnceConnected() {
        if (request == null) return
        job?.cancel()
        mutableProgress.update { it?.copy(open = false) }
        job = scope.launch {
            tv.status.first { it is TvLinkStatus.Ready }
            run()
        }
    }

    /** Stops a running send, or one that waits for a TV, and forgets it. */
    fun cancel() {
        job?.cancel()
        forget()
    }

    /** Opens the sheet again. */
    fun open() = mutableProgress.update { it?.copy(open = true) }

    /**
     * Closes the sheet: a running send goes on, a finished one is forgotten. Does nothing when no sheet is showing, so
     * a picture that waits for a TV keeps waiting.
     */
    fun close() {
        val showing = mutableProgress.value?.takeIf { it.open } ?: return
        if (showing.running) mutableProgress.update { it?.copy(open = false) } else cancel()
    }

    private fun forget() {
        request = null
        prepared = null
        mutableProgress.value = null
    }

    private fun run() {
        val picture = request ?: return
        job?.cancel()
        mutableProgress.value = SendProgress(picture.title, picture.preview, SendStage.Preparing)
        job = scope.launch {
            val file = prepared ?: catchingFailure { picture.prepare() }.getOrElse { failure ->
                // Only a PictureProblem is worded for the user; anything else would be a technical text.
                val reason = (failure as? PictureProblem)?.message ?: "The picture could not be prepared. Try again."
                mutableProgress.update { it?.copy(stage = SendStage.NotPrepared(reason), open = true) }
                return@launch
            }
            prepared = file
            end(tv.deliver(file) { step -> mutableProgress.update { it?.copy(stage = SendStage.OnTheWay(step)) } })
        }
    }

    /**
     * With the sheet closed, a good end is one line and the send is forgotten; anything the user has to act on opens
     * the sheet again.
     */
    private fun end(outcome: TvOutcome) {
        val news = when (outcome) {
            TvOutcome.Shown -> "On your TV"
            TvOutcome.Unconfirmed -> "Sent. Check the TV's screen."
            TvOutcome.NoTv, is TvOutcome.Failed -> null
        }
        if (news != null && mutableProgress.value?.open == false) {
            forget()
            onSay(news)
        } else {
            mutableProgress.update { it?.copy(stage = SendStage.Ended(outcome), open = true) }
        }
    }
}
