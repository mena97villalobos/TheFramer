package com.mena97villalobos.theframer.tv.protocol

/**
 * Everything that can go wrong talking to the TV. Messages never contain the token or a URL, so they are safe to show
 * and to log.
 */
internal sealed class FrameTvException(message: String) : Exception(message) {
    /** The TV could not be reached at all: wrong address, TV off, not on this network. */
    class Unreachable(what: String) : FrameTvException("Could not reach $what")

    /** Something else answers at the address the TV had: the router gave it to another device. */
    class OtherDevice : FrameTvException("Another device has the TV's address")

    /** Allow was not pressed: the TV said `ms.channel.timeOut`, or it was [silent] all the time it was given. */
    class PairingTimedOut(val silent: Boolean = false) : FrameTvException("The TV did not allow the connection in time")

    /** `ms.channel.unauthorized`: the user pressed Deny. */
    class PairingDenied : FrameTvException("The TV refused the connection")

    /** The art channel closed with `ms.channel.timeOut`: the stored token is missing or no longer valid. */
    class TokenRejected : FrameTvException("The TV rejected the stored pairing")

    /** The art channel opened but never became ready. */
    class NotReady : FrameTvException("The TV's art service did not answer")

    /** No reply to [request] in time; 4.x and later TVs stay silent for requests they do not know. */
    class NoReply(val request: String) : FrameTvException("The TV did not answer $request")

    /** An `error` event for one of our requests, with the TV's string `error_code`. */
    class TvError(val request: String, val code: String) : FrameTvException("The TV refused $request (code $code)") {
        /** The TV does not have the picture that was asked for. */
        val meansMissing: Boolean get() = code.trim() == "-4"

        /** The TV has no time for the request just now. */
        val meansBusy: Boolean get() = code.trim() == "-10"
    }

    /** Every byte of the picture was sent, but the TV neither confirmed it nor lists it. */
    class UploadNotConfirmed : FrameTvException("The TV did not confirm the picture")

    /** Somebody stopped connecting, or forgot the TV, before there was a connection. */
    class CalledOff : FrameTvException("Connecting to the TV was stopped")

    /** The connection dropped in the middle of a request. */
    class ConnectionLost : FrameTvException("The connection to the TV dropped")

    /** The TV answered with something this app cannot read. */
    class Protocol(detail: String) : FrameTvException("Unexpected reply from the TV: $detail")

    /** The upload socket failed while sending the picture. */
    class TransferFailed : FrameTvException("Sending the picture to the TV failed")
}

/** Plain-language meaning of a TV `error_code`, from the codes reported by the samsungtvws projects. */
internal fun describeTvErrorCode(code: String): String = when (code.trim()) {
    "-1" -> "the TV reported a general failure"
    "-2" -> "the TV refused permission (art terms not accepted?)"
    "-4" -> "the TV could not find that picture"
    "-6", "-7" -> "the TV did not accept the request's parameters"
    "-9" -> "this TV does not support that request"
    "-10" -> "the TV is busy, try again in a moment"
    "-11" -> "the TV's My Photos storage is full"
    "-14" -> "the TV's storage is full"
    else -> "the TV reported error $code"
}
