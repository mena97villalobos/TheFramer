package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.SelectOutcome
import com.mena97villalobos.theframer.tv.protocol.UploadProgress
import com.mena97villalobos.theframer.tv.protocol.contentList
import com.mena97villalobos.theframer.tv.protocol.findSentAt
import com.mena97villalobos.theframer.tv.protocol.isAnswering

/** An exported JPEG on its way to the TV: its file, and its name for the pictures on the TV. */
internal data class OutgoingPicture(val path: String, val title: String?, val artist: String?)

/** Where a picture is on the TV; [reused] when it was there already and nothing was uploaded. */
internal data class PlacedPicture(val contentId: String, val reused: Boolean)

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

    /**
     * Uploads [picture] unless the TV has it, and shows it. Connects first if needed, pairing included: the user asked
     * for it. Never throws for a TV problem.
     */
    suspend fun deliver(picture: OutgoingPicture, onStep: (TvStep) -> Unit): TvOutcome {
        var onTv = false
        val result = access.withSession(ConnectMode.Asked) { connection ->
            onStep(TvStep.Sending(null))
            val placed = place(connection, picture) { onStep(TvStep.Sending(it)) }
            onTv = true
            onStep(TvStep.Showing)
            showPlaced(connection, picture, placed) { onStep(TvStep.Sending(it)) }
        }
        result?.exceptionOrNull()?.let { logTvFailure("Sending the picture failed", it) }
        return when {
            result == null -> TvOutcome.NoTv

            else -> result.fold(
                onSuccess = { if (it == SelectOutcome.Confirmed) TvOutcome.Shown else TvOutcome.Unconfirmed },
                onFailure = { TvOutcome.Failed(it.userMessage(), onTv) },
            )
        }
    }

    /** Uploads [picture] over [connection] unless the TV has it. Runs inside [TvSessionAccess.withSession]. */
    suspend fun place(
        connection: TvConnection,
        picture: OutgoingPicture,
        onProgress: (Float?) -> Unit,
    ): PlacedPicture = findPlaced(connection, picture)?.let { PlacedPicture(it, reused = true) }
        ?: PlacedPicture(upload(connection, picture, onProgress), reused = false)

    /** Shows [placed]; when the TV refuses a picture from an earlier send, it is gone there and is sent anew. */
    private suspend fun showPlaced(
        connection: TvConnection,
        picture: OutgoingPicture,
        placed: PlacedPicture,
        onProgress: (Float?) -> Unit,
    ): SelectOutcome = try {
        connection.session.show(placed.contentId)
    } catch (refused: FrameTvException.TvError) {
        if (!placed.reused) throw refused
        log.remove(connection.tv.tvKey, setOf(placed.contentId))
        connection.session.show(upload(connection, picture, onProgress))
    }

    private suspend fun findPlaced(connection: TvConnection, picture: OutgoingPicture): String? {
        val session = connection.session
        val sent = log.contentId(connection.tv.tvKey, picture.path)
        val startedAt = unconfirmed[picture.path]
        return when {
            // A list that cannot be read says nothing against it; a picture that is gone is refused when it is shown.
            sent != null -> sent.takeIf { session.fromList { contentList().any { it.contentId == sent } } != false }

            startedAt != null -> session.fromList { findSentAt(startedAt) }?.also { note(connection, picture, it) }

            else -> null
        }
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
