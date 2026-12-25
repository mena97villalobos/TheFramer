package com.mena97villalobos.theframer.send

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.fit.catchingFailure
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A picture to put on the TV: its [title], a [preview] the image loader can show (a URL or a file), and how to
 * [prepare] the 3840 x 2160 file. [prepare] runs once; trying again uses the file it made.
 */
class SendRequest(val title: String, val preview: Any?, val prepare: suspend () -> ExportedImage)

/** Where a send is. */
sealed interface SendStage {
    /** Getting the picture and cropping it. */
    data object Preparing : SendStage

    /** On its way: connecting, uploading or showing. */
    data class OnTheWay(val step: TvStep) : SendStage

    /** Over; [outcome] says how. */
    data class Ended(val outcome: TvOutcome) : SendStage
}

/** One send, as the sheet shows it. [open] is false when the user closed the sheet and the work goes on. */
data class SendProgress(val title: String, val preview: Any?, val stage: SendStage, val open: Boolean = true)

/** Puts pictures on the TV in one step: prepare, connect, upload, show. One at a time, for the whole app. */
@Stable
class SendController internal constructor(private val tv: TvLink, private val scope: CoroutineScope) {
    private val mutableProgress = MutableStateFlow<SendProgress?>(null)
    private var job: Job? = null
    private var request: SendRequest? = null
    private var prepared: ExportedImage? = null

    /** The send that is running, or the last one until it is dismissed; null when there is none. */
    val progress: StateFlow<SendProgress?> = mutableProgress.asStateFlow()

    /** Sends [picture]. While another send runs, only its sheet is opened again. */
    fun send(picture: SendRequest) {
        if (job?.isActive == true) {
            open()
            return
        }
        request = picture
        prepared = null
        run()
    }

    /** Tries the last picture again from the step that failed. */
    fun retry() {
        if (job?.isActive != true && request != null) run()
    }

    /** Stops a running send, and forgets it. */
    fun cancel() {
        job?.cancel()
        dismiss()
    }

    /** Opens the sheet again. */
    fun open() = mutableProgress.update { it?.copy(open = true) }

    /** Closes the sheet: a running send goes on, a finished one is forgotten. */
    fun close() {
        mutableProgress.update { if (it?.stage is SendStage.Ended) null else it?.copy(open = false) }
    }

    private fun dismiss() {
        mutableProgress.value = null
    }

    private fun run() {
        val picture = request ?: return
        mutableProgress.value = SendProgress(picture.title, picture.preview, SendStage.Preparing)
        job = scope.launch {
            val file = prepared ?: catchingFailure { picture.prepare() }.getOrElse { failure ->
                val reason = failure.message ?: "The picture could not be prepared."
                end(TvOutcome.Failed(reason, onTv = false))
                return@launch
            }
            prepared = file
            end(tv.deliver(file) { step -> stage(SendStage.OnTheWay(step)) })
        }
    }

    private fun stage(stage: SendStage) = mutableProgress.update { it?.copy(stage = stage) }

    /** The end of a send opens the sheet again when the user has to do something about it. */
    private fun end(outcome: TvOutcome) = mutableProgress.update {
        it?.copy(stage = SendStage.Ended(outcome), open = it.open || outcome !is TvOutcome.Shown)
    }
}
