package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.SelectOutcome
import com.mena97villalobos.theframer.tv.protocol.UploadProgress
import com.mena97villalobos.theframer.tv.protocol.findSentAt
import com.mena97villalobos.theframer.tv.protocol.isAnswering
import com.mena97villalobos.theframer.tv.protocol.lists

/** An exported JPEG on its way to the TV: its file, and its name for the pictures on the TV. */
internal data class OutgoingPicture(val path: String, val title: String?, val artist: String?)

/** How the app knows that a picture is on the TV. */
internal enum class Placement {
    /** It was uploaded just now. */
    Uploaded,

    /** It was sent before, and the TV lists it. */
    Listed,

    /** It was sent before, and the TV's list does not tell whether it is still there. */
    Assumed,
}

/** Where a picture is on the TV, and how sure that is. */
internal data class PlacedPicture(val contentId: String, val placement: Placement)

/**
 * Puts exported pictures on the TV, each one once. What was sent before is looked up in [log], and an upload whose
 * confirmation never came is looked up on the TV by the date it was sent with, before anything is sent again.
 */
internal class TvPictureSender(
    private val access: TvSessionAccess,
    private val platform: TvPlatform,
    private val log: TvSendLog,
) {
    /** The date each upload was started with that has not ended well yet, by export path. */
    private val unconfirmed = mutableMapOf<String, String>()

    /** The exports, by path, that the TV would not show although it had been sent them a moment before. */
    private val refusedWhenNew = mutableSetOf<String>()

    /**
     * Uploads [picture] unless the TV has it, and shows it. Connects first if needed, pairing included: the user asked
     * for it. Never throws for a TV problem.
     */
    suspend fun deliver(picture: OutgoingPicture, onStep: (TvStep) -> Unit): TvOutcome {
        var onTv = false
        val result = access.withSession(ConnectMode.Asked) { connection ->
            onStep(TvStep.Sending(null))
            val placed = place(connection, picture, toShow = true) { onStep(TvStep.Sending(it)) }
            onTv = true
            onStep(TvStep.Showing)
            showPlaced(connection, picture, placed) { onStep(TvStep.Sending(it)) }
        }
        return when {
            result == null -> TvOutcome.NoTv

            else -> result.fold(
                onSuccess = { if (it == SelectOutcome.Confirmed) TvOutcome.Shown else TvOutcome.Unconfirmed },
                onFailure = { TvOutcome.Failed(it.userMessage(), onTv) },
            )
        }
    }

    /**
     * Uploads [picture] over [connection] unless the TV has it. Runs inside [TvSessionAccess.withSession]. Where the
     * TV's list does not tell, an earlier send counts only [toShow] the picture next: that finds out if it is gone, and
     * nothing else would.
     */
    suspend fun place(
        connection: TvConnection,
        picture: OutgoingPicture,
        toShow: Boolean,
        onProgress: (Float?) -> Unit,
    ): PlacedPicture = findPlaced(connection, picture)?.takeIf { toShow || it.placement == Placement.Listed }
        ?: PlacedPicture(upload(connection, picture, onProgress), Placement.Uploaded)

    /** Shows [placed], and sends it anew when the TV's refusal can mean that it is gone from there. */
    private suspend fun showPlaced(
        connection: TvConnection,
        picture: OutgoingPicture,
        placed: PlacedPicture,
        onProgress: (Float?) -> Unit,
    ): SelectOutcome = try {
        showCopy(connection, picture, placed)
    } catch (refused: FrameTvException.TvError) {
        if (!placed.placement.mayBeGone(refused, picture.path in refusedWhenNew)) throw refused
        log.remove(connection.tv.tvKey, setOf(placed.contentId))
        val anew = PlacedPicture(upload(connection, picture, onProgress), Placement.Uploaded)
        showCopy(connection, picture, anew)
    }

    /** Shows [placed], and notes whether the TV refuses even what it was sent a moment ago. */
    private suspend fun showCopy(
        connection: TvConnection,
        picture: OutgoingPicture,
        placed: PlacedPicture,
    ): SelectOutcome = try {
        connection.session.show(placed.contentId).also { refusedWhenNew -= picture.path }
    } catch (refused: FrameTvException.TvError) {
        if (placed.placement == Placement.Uploaded) refusedWhenNew += picture.path
        throw refused
    }

    /** Where [picture] is on the TV from an earlier send, or null when it has to be uploaded. */
    private suspend fun findPlaced(connection: TvConnection, picture: OutgoingPicture): PlacedPicture? {
        val sent = log.contentId(connection.tv.tvKey, picture.path) ?: return findUnconfirmed(connection, picture)
        return when (connection.session.fromList { lists(sent) }) {
            true -> PlacedPicture(sent, Placement.Listed)

            // Forgotten at once, or it would hide a later copy that the TV has but never confirmed.
            false -> {
                log.remove(connection.tv.tvKey, setOf(sent))
                findUnconfirmed(connection, picture)
            }

            null -> PlacedPicture(sent, Placement.Assumed)
        }
    }

    /** The copy of [picture] that the TV never confirmed, if it lists one with the date that one was sent with. */
    private suspend fun findUnconfirmed(connection: TvConnection, picture: OutgoingPicture): PlacedPicture? =
        unconfirmed[picture.path]
            ?.let { startedAt -> connection.session.fromList { findSentAt(startedAt) } }
            ?.let { found ->
                note(connection, picture, found)
                PlacedPicture(found, Placement.Listed)
            }

    private suspend fun upload(
        connection: TvConnection,
        picture: OutgoingPicture,
        onProgress: (Float?) -> Unit,
    ): String {
        val bytes = runCatchingTv { platform.readImage(picture.path) }
            .getOrElse { throw PictureProblem("This picture is no longer on the phone.", it) }
        val startedAt = platform.imageDateNow()
        unconfirmed[picture.path] = startedAt
        return connection.session.upload(bytes, startedAt) { onProgress(it.fraction()) }
            .also { note(connection, picture, it) }
    }

    private suspend fun note(connection: TvConnection, picture: OutgoingPicture, contentId: String) {
        unconfirmed.remove(picture.path)
        log.add(SentPicture(connection.tv.tvKey, contentId, picture.path, picture.title, picture.artist))
    }
}

/**
 * Whether [refusal] can mean that the picture is gone. Where the TV lists it, only when the TV says so itself: each
 * wrong guess would leave one more copy there. Where the list does not tell, anything but "busy" can, because the code
 * a 2026 Frame has for a missing picture was never seen; but not on a TV that [refusesNewOnes] as well, whose refusal
 * says nothing about this one.
 */
private fun Placement.mayBeGone(refusal: FrameTvException.TvError, refusesNewOnes: Boolean): Boolean = when (this) {
    Placement.Uploaded -> false
    Placement.Listed -> refusal.meansMissing
    Placement.Assumed -> refusal.meansMissing || !(refusesNewOnes || refusal.meansBusy)
}

/** What [read] finds in the TV's list, or null when the TV is there but its list cannot be had. */
private suspend fun <T : Any> ArtSession.fromList(read: suspend ArtSession.() -> T?): T? = try {
    read()
} catch (_: FrameTvException.Protocol) {
    null
} catch (_: FrameTvException.TvError) {
    null
} catch (silent: FrameTvException.NoReply) {
    if (isAnswering()) null else throw silent
}

/**
 * Shows [contentId]. Some TVs never confirm that, but neither does one that is gone: after silence the TV is asked
 * whether it is still there, so that a picture sent into the void is not called sent.
 */
internal suspend fun ArtSession.show(contentId: String): SelectOutcome {
    val outcome = select(contentId)
    if (outcome == SelectOutcome.SentNotConfirmed && !isAnswering()) throw FrameTvException.ConnectionLost()
    return outcome
}

/** How much of the picture has left the phone; null while the TV has not opened its socket yet. */
private fun UploadProgress.fraction(): Float? = when (this) {
    UploadProgress.Requesting -> null
    is UploadProgress.Transferring -> if (total > 0) sent.toFloat() / total else 0f
    UploadProgress.Confirming -> 1f
}
