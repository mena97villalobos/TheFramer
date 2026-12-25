package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import kotlinx.coroutines.CancellationException

/** What to do when the TV is not found; the title above it names the TV. */
internal const val NOT_FOUND_HELP = "Turn it on and check that the phone is on the same Wi-Fi."

/** Said when the phone's own settings keep the app from the TV (Android 17 and later). */
internal const val LOCAL_NETWORK_NEEDED =
    "TheFramer cannot reach the devices on your Wi-Fi. Allow it in the phone's settings for this app."

/** Like runCatching, but lets cancellation through. */
internal inline fun <T> runCatchingTv(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** Whether the TV does not know this phone (any more), so that only pressing Allow on it helps. */
internal fun Throwable.meansNotPaired(): Boolean = this is FrameTvException.TokenRejected ||
    this is FrameTvException.PairingTimedOut ||
    this is FrameTvException.PairingDenied

/** A sentence for the user. Never includes URLs, codes or tokens. */
internal fun Throwable.userMessage(): String = when (this) {
    is PictureProblem -> message
    is FrameTvException -> tvMessage()
    else -> "Something went wrong between the phone and the TV. Try again."
}

private fun FrameTvException.tvMessage(): String = when (this) {
    is FrameTvException.Unreachable -> "The TV did not answer. $NOT_FOUND_HELP"

    is FrameTvException.OtherDevice ->
        "Another device answers at the TV's address now. Open the TV's screen and look for the TV again."

    is FrameTvException.PairingTimedOut ->
        "Nobody pressed Allow on the TV in time. Try again and press Allow within 30 seconds."

    is FrameTvException.PairingDenied -> "The TV refused this phone. Try again and press Allow on the TV this time."

    is FrameTvException.TokenRejected ->
        "The TV does not know this phone any more. Connect again and press Allow on the TV."

    is FrameTvException.NotReady -> "The TV is on, but its art mode did not answer. Wait a minute and try again."

    is FrameTvException.NoReply -> "The TV stopped answering. Try again; if it repeats, restart the TV."

    is FrameTvException.UploadNotConfirmed ->
        "The TV did not say that it kept the picture. Look at the pictures on the TV, then try again."

    is FrameTvException.TvError -> refusal()

    is FrameTvException.CalledOff -> "Connecting to the TV was stopped. Try again when you are ready."

    is FrameTvException.ConnectionLost -> "The connection to the TV dropped. Try again."

    is FrameTvException.TransferFailed -> "The transfer to the TV was cut off. Try again."

    is FrameTvException.Protocol -> "The TV answered in a way this app does not understand."
}

/** Why the TV did not do it and what helps. The code itself is for the log only. */
private fun FrameTvException.TvError.refusal(): String = when {
    meansFull -> "The TV is full. Delete some pictures there, then send this one again."

    meansBusy -> "The TV is busy. Try again in a moment."

    meansMissing -> "That picture is no longer on the TV."

    meansTermsNotAccepted ->
        "The TV does not allow it yet. Open art mode on the TV and accept its terms, then try again."

    else -> "The TV could not do that. Try again."
}
