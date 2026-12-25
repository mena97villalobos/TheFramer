package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.core.titleInSentence
import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvPresence
import com.mena97villalobos.theframer.tv.TvStep
import com.mena97villalobos.theframer.tv.UNNAMED_TV

private const val PERCENT = 100

/** What the user can do at one moment of a send. */
internal enum class SendAction(val label: String) {
    Done("Done"),
    ShowAgain("Show it again"),
    FindTv("Find my TV"),
    NotNow("Not now"),
    TryAgain("Try again"),
    Close("Close"),
    OpenSettings("Open settings"),
}

/**
 * One moment of a send: the sheet's [title], the [line] under it, the step it is at from 0 to [SEND_STEPS] while it is
 * going on, and its buttons, the main one first.
 */
internal data class SendMoment(
    val title: String,
    val line: String,
    val step: Int? = null,
    val actions: List<SendAction> = emptyList(),
) {
    /** Whether the work can still be stopped: not once the TV has the picture and is asked to show it. */
    val canCancel: Boolean get() = step != null && step < STEP_SHOW
}

/** Getting the picture, connecting, sending, showing. */
internal const val SEND_STEPS = 4
private const val STEP_PREPARE = 0
private const val STEP_CONNECT = 1
private const val STEP_SEND = 2
private const val STEP_SHOW = 3

private val again = listOf(SendAction.TryAgain, SendAction.Close)

/** The name of the TV this status is about, null when there is none yet. */
internal val TvLinkStatus.tvName: String?
    get() = when (this) {
        TvLinkStatus.None -> null
        is TvLinkStatus.Away -> name
        is TvLinkStatus.Connecting -> name
        is TvLinkStatus.Ready -> name
    }

/** What the sheet says about [progress]. [reachable] is false when the phone keeps the app off the local network. */
internal fun sendMoment(progress: SendProgress, tv: TvLinkStatus, reachable: Boolean = true): SendMoment {
    // The stand-in for a TV without a name of its own is no name in the middle of a sentence.
    val name = tv.tvName?.takeIf { it != UNNAMED_TV } ?: "your TV"
    return when (val stage = progress.stage) {
        SendStage.Preparing -> SendMoment("Sending to $name", "Getting the picture", STEP_PREPARE)

        is SendStage.OnTheWay -> onTheWay(stage.step, name)

        is SendStage.NotPrepared ->
            SendMoment(
                "Could not get the picture",
                stage.reason,
                actions = listOf(SendAction.TryAgain, SendAction.Close),
            )

        is SendStage.Ended -> when (val outcome = stage.outcome) {
            TvOutcome.Shown ->
                SendMoment("On your TV", "${progress.title} is on $name.", actions = listOf(SendAction.Done))

            // Not a success the app can vouch for, so it never reads like one.
            TvOutcome.Unconfirmed -> SendMoment(
                title = "Sent",
                line = "The TV has the picture but did not say it is showing it. Check the screen.",
                actions = listOf(SendAction.Done, SendAction.ShowAgain),
            )

            TvOutcome.NoTv -> SendMoment(
                title = "Connect your TV first",
                line = "The picture is sent as soon as the TV is connected.",
                actions = listOf(SendAction.FindTv, SendAction.NotNow),
            )

            is TvOutcome.Failed -> failed(outcome, tv, reachable)
        }
    }
}

private fun onTheWay(step: TvStep, name: String): SendMoment = when (step) {
    is TvStep.Connecting -> if (step.needsAllow) {
        SendMoment("Press Allow on the TV", "It waits about 30 seconds.", STEP_CONNECT)
    } else {
        SendMoment("Sending to $name", "Connecting", STEP_CONNECT)
    }

    is TvStep.Sending -> {
        val line = step.fraction?.let { "Sending ${percent(it)}%" } ?: "Waiting for the TV"
        SendMoment("Sending to $name", line, STEP_SEND)
    }

    TvStep.Showing -> SendMoment("Sending to $name", "Showing it", STEP_SHOW)
}

private fun failed(outcome: TvOutcome.Failed, tv: TvLinkStatus, reachable: Boolean): SendMoment = when {
    outcome.onTv -> SendMoment("The TV did not show it", outcome.message, actions = again)

    !reachable -> SendMoment(
        title = "TheFramer cannot reach your Wi-Fi devices",
        line = "Allow it in the phone's settings for this app.",
        actions = listOf(SendAction.OpenSettings, SendAction.Close),
    )

    (tv as? TvLinkStatus.Away)?.presence == TvPresence.NotFound -> SendMoment(
        title = "${tv.name} did not answer",
        line = "Turn it on and check that the phone is on the same Wi-Fi.",
        actions = again,
    )

    else -> SendMoment("The picture did not arrive", outcome.message, actions = again)
}

/** One line about a send whose sheet is closed, for a banner on another screen; null when there is nothing to say. */
internal fun closedSendLine(progress: SendProgress?): String? {
    if (progress == null || progress.open) return null
    val title = titleInSentence(progress.title)
    val step = (progress.stage as? SendStage.OnTheWay)?.step
    return when {
        progress.stage == SendStage.Ended(TvOutcome.NoTv) -> "${progress.title} is sent as soon as the TV is connected."
        step is TvStep.Connecting && step.needsAllow -> "Press Allow on the TV to send $title."
        step is TvStep.Sending && step.fraction != null -> "Sending $title, ${percent(step.fraction)}%"
        progress.running -> "Sending $title"
        else -> null
    }
}

private fun percent(fraction: Float): Int = (fraction * PERCENT).toInt()
