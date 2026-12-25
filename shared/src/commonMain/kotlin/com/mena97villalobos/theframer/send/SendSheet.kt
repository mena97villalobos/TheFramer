package com.mena97villalobos.theframer.send

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.StepProgress
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.OnForeground
import com.mena97villalobos.theframer.core.rememberOpenAppSettings
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.TvView
import com.mena97villalobos.theframer.kit.landscape
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.TvStep
import com.mena97villalobos.theframer.tv.rememberLocalNetworkAccess

/** The share of a landscape sheet its picture takes, so that the text and buttons beside it stay in view. */
private const val LANDSCAPE_PICTURE_SHARE = 0.42f

/** Follows the app's send over whatever screen is open. [onFindTv] opens the TV screen. */
@Composable
internal fun SendSheet(controller: SendController, tv: TvLink, onFindTv: () -> Unit) {
    val progress by controller.progress.collectAsState()
    val current = progress ?: return
    // Also while the sheet is closed: a phone that goes to sleep in the middle of an upload may stop it.
    Box(if (current.running) Modifier.keepScreenOn() else Modifier) {
        if (current.open) OpenSendSheet(current, controller, tv, onFindTv)
    }
}

@Composable
private fun OpenSendSheet(current: SendProgress, controller: SendController, tv: TvLink, onFindTv: () -> Unit) {
    val status by tv.status.collectAsState()
    val moment = sendMoment(current, status, reachable = mayReachTheTv(current.stage))
    val openSettings = rememberOpenAppSettings()
    val act: (SendAction) -> Unit = { action ->
        when (action) {
            SendAction.Done, SendAction.Close, SendAction.NotNow -> controller.close()

            SendAction.TryAgain, SendAction.ShowAgain -> controller.retry()

            SendAction.FindTv -> {
                controller.sendOnceConnected()
                onFindTv()
            }

            SendAction.OpenSettings -> openSettings()
        }
    }
    BottomSheet(onDismiss = controller::close, paneTitle = "Send to TV", wrapContent = true, scrollable = true) {
        if (landscape) {
            Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s24)) {
                SentPicture(current, Modifier.weight(LANDSCAPE_PICTURE_SHARE))
                Column(
                    modifier = Modifier.weight(1f - LANDSCAPE_PICTURE_SHARE),
                    verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
                ) {
                    MomentTitle(moment.title)
                    MomentBody(current, moment, controller::cancel, act)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
                MomentTitle(moment.title)
                SentPicture(current, Modifier.fillMaxWidth())
                MomentBody(current, moment, controller::cancel, act)
            }
        }
    }
}

/** Whether Android lets the app reach the TV, read again for each [stage] and after a trip to the settings. */
@Composable
private fun mayReachTheTv(stage: SendStage): Boolean {
    val access = rememberLocalNetworkAccess()
    var visits by remember { mutableIntStateOf(0) }
    OnForeground { visits++ }
    return remember(stage, visits) { access.granted }
}

@Composable
private fun MomentTitle(title: String) {
    BasicText(
        text = title,
        // Polite: "Press Allow on the TV" has a time limit, so it is said without being looked for.
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
    )
}

@Composable
private fun SentPicture(current: SendProgress, modifier: Modifier = Modifier) {
    when (val preview = current.preview) {
        is UncroppedPreview -> TvView(preview.url, current.title, modifier)
        else -> Picture(preview, current.title, modifier.aspectRatio(PANEL_ASPECT))
    }
}

/** The steps while the send is going on, the line that says what is happening, and what can be done about it. */
@Composable
private fun MomentBody(current: SendProgress, moment: SendMoment, onCancel: () -> Unit, onAct: (SendAction) -> Unit) {
    val counting = ((current.stage as? SendStage.OnTheWay)?.step as? TvStep.Sending)?.fraction != null
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s12)) {
        if (moment.step != null) StepProgress(current = moment.step, steps = SEND_STEPS)
        BasicText(
            text = moment.line,
            // Each step is announced; the percentage is not, it changes several times a second.
            modifier = if (counting) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = sansStyle(DesignTypeScale.bodyLarge, color = LocalDesignColors.current.TextSubtle),
        )
        if (moment.step != null) {
            // Keeps its height once there is nothing left to cancel, so the sheet does not jump at the last step.
            Box(Modifier.fillMaxWidth().heightIn(min = LocalDesignMetrics.current.touchTarget)) {
                if (moment.canCancel) TextActionButton("Cancel", onCancel, Modifier.fillMaxWidth())
            }
        } else {
            MomentActions(moment.actions, onAct)
        }
    }
}

@Composable
private fun MomentActions(actions: List<SendAction>, onAct: (SendAction) -> Unit) {
    val main = actions.firstOrNull() ?: return
    val other = actions.getOrNull(1)
    if (other == null) {
        SolidButton(main.label, { onAct(main) }, Modifier.fillMaxWidth())
    } else {
        ButtonPair(
            firstLabel = main.label,
            secondLabel = other.label,
            first = { label, slot -> SolidButton(label, { onAct(main) }, slot) },
            second = { label, slot ->
                OutlineButton(label, { onAct(other) }, slot, contentPadX = DesignSpace.s12)
            },
        )
    }
}
