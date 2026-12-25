package com.mena97villalobos.theframer.core

import com.mena97villalobos.theframer.fit.catchingFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What another app handed over with its share button. */
internal sealed interface SharedPicture {
    /** On its way into the app's own storage; a picture that is still in the cloud takes a while. */
    data object Arriving : SharedPicture

    /** Here: [source] is the app's own copy. */
    data class Arrived(val source: ImageSource.Local) : SharedPicture

    /** Nothing the app can open; [reason] is a sentence for the user. */
    data class Refused(val reason: String) : SharedPicture
}

/**
 * The last thing another app shared, until the app has dealt with it: [clear] takes it out, so nothing is opened twice.
 * It is outside the composition because a share can be what starts the app.
 */
internal class ShareInbox(private val scope: CoroutineScope) {
    private val mutableLatest = MutableStateFlow<SharedPicture?>(null)
    private var job: Job? = null

    /** What was shared last; null when there is nothing left to deal with. */
    val latest: StateFlow<SharedPicture?> = mutableLatest.asStateFlow()

    /** Takes in one picture; [copy] makes the app's own copy of it. A newer share takes the place of an older one. */
    fun receive(copy: suspend () -> ImageSource.Local) {
        clear()
        mutableLatest.value = SharedPicture.Arriving
        job = scope.launch {
            val copied = catchingFailure { copy() }
            // A copy that fails after it was given up throws its own failure and not the cancellation.
            ensureActive()
            mutableLatest.value = copied.fold(
                onSuccess = { SharedPicture.Arrived(it) },
                onFailure = { failure ->
                    val reason = (failure as? PictureProblem)?.message
                    SharedPicture.Refused(reason ?: "The picture could not be opened. Try sharing it again.")
                },
            )
        }
    }

    /** Takes in something the app does not open; [reason] says why. */
    fun refuse(reason: String) {
        clear()
        mutableLatest.value = SharedPicture.Refused(reason)
    }

    /** Whatever was shared is dealt with; one that is still arriving is given up. */
    fun clear() {
        job?.cancel()
        mutableLatest.value = null
    }
}

/** The app's one inbox. */
internal val shareInbox: ShareInbox by lazy { ShareInbox(MainScope()) }
