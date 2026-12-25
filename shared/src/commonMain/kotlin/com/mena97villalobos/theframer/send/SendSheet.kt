package com.mena97villalobos.theframer.send

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.MeterBar
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvStep

private const val PERCENT = 100

/** Follows the app's send over whatever screen is open. [onFindTv] opens the TV screen. */
@Composable
internal fun SendSheet(controller: SendController, onFindTv: () -> Unit) {
    val progress by controller.progress.collectAsState()
    val current = progress?.takeIf { it.open } ?: return
    BottomSheet(onDismiss = controller::close, paneTitle = "Send to TV", wrapContent = true, scrollable = true) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = DesignSpace.s24),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            BasicText(
                text = current.stage.headline(),
                modifier = Modifier.semantics { heading() },
                style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
            )
            Picture(current.preview, current.title, Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT))
            when (val stage = current.stage) {
                is SendStage.Ended -> SendEnd(stage.outcome, controller, onFindTv)
                else -> SendRunning(stage, controller)
            }
        }
    }
}

@Composable
private fun SendRunning(stage: SendStage, controller: SendController) {
    val fraction = ((stage as? SendStage.OnTheWay)?.step as? TvStep.Sending)?.fraction
    MeterBar(caption = stage.line(), fraction = fraction, live = true)
    TextActionButton(text = "Cancel", onClick = controller::cancel, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SendEnd(outcome: TvOutcome, controller: SendController, onFindTv: () -> Unit) {
    when (outcome) {
        TvOutcome.Shown -> SolidButton("Done", controller::close, Modifier.fillMaxWidth())

        TvOutcome.Unconfirmed -> {
            SectionBlurb("The TV has the picture but did not say it is showing it. Check the screen.")
            SolidButton("Done", controller::close, Modifier.fillMaxWidth())
        }

        TvOutcome.NoTv -> {
            SectionBlurb("The picture is ready. Connect the TV once, and it can be sent.")
            SolidButton("Find my TV", { controller.close().also { onFindTv() } }, Modifier.fillMaxWidth())
        }

        is TvOutcome.Failed -> {
            SectionBlurb(outcome.message)
            SolidButton("Try again", controller::retry, Modifier.fillMaxWidth())
        }
    }
}

private fun SendStage.headline(): String = when (this) {
    is SendStage.Ended -> when (val end = outcome) {
        TvOutcome.Shown -> "On your TV"
        TvOutcome.Unconfirmed -> "Sent"
        TvOutcome.NoTv -> "Connect your TV first"
        is TvOutcome.Failed -> if (end.onTv) "The TV did not show it" else "The picture did not arrive"
    }

    is SendStage.OnTheWay -> if ((step as? TvStep.Connecting)?.needsAllow == true) "Press Allow on the TV" else SENDING

    SendStage.Preparing -> SENDING
}

private const val SENDING = "Sending to the TV"

private fun SendStage.line(): String = when (val step = (this as? SendStage.OnTheWay)?.step) {
    null -> "Getting the picture ready"
    is TvStep.Connecting -> if (step.needsAllow) "It waits about 30 seconds" else "Connecting"
    is TvStep.Sending -> step.fraction?.let { "Sending ${(it * PERCENT).toInt()}%" } ?: "Waiting for the TV"
    TvStep.Showing -> "Showing it"
}
