package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.MeterBar
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.component.StepProgress
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.data.FactList
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.FramePanel

@Composable
internal fun ConnectedSection(connected: ConnectionState.Connected) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("Connected TV")
        SectionCard {
            FactList(Modifier.padding(DesignSpace.s16)) {
                Fact("Name", connected.info.name ?: "Unknown")
                Fact("Model", listOfNotNull(connected.info.modelName, connected.info.model).joinToString(" / "))
                Fact("Address", connected.host, mono = true)
                Fact("Art mode support", if (connected.info.frameTvSupport) "Yes" else "Not reported")
                Fact("Token pairing", if (connected.info.tokenAuthSupport) "Yes" else "Not reported")
                Fact("Art API", connected.apiVersion ?: "Did not answer", mono = connected.apiVersion != null)
                Fact("Art mode", connected.artMode?.let { if (it == "on") "On" else "Off" } ?: "Did not answer")
            }
        }
    }
}

@Composable
internal fun ImagePreview(image: ExportedImage) {
    SectionCard {
        AsyncImage(
            model = "file://${image.path}",
            contentDescription = image.credit?.let { "${it.title} by ${it.artist}" } ?: "The picture to send",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(FramePanel.WIDTH.toFloat() / FramePanel.HEIGHT),
        )
    }
}

@Composable
internal fun SendSection(image: ExportedImage, send: SendState, controller: TvController) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("Picture")
        ImagePreview(image)
        SectionBlurb("${image.width} x ${image.height} JPEG, ${formatSize(image.sizeBytes)}", subdued = true)
        when (send) {
            SendState.Idle -> SolidButton("Send to Frame", { controller.send(image) }, Modifier.fillMaxWidth())

            is SendState.Uploading -> SendProgress(send)

            is SendState.Uploaded -> {
                StepProgress(current = SendStep.Showing.ordinal, steps = SendStep.entries.size)
                InfoBanner(StatusTone.Ok, DesignIcons.Check, "The TV saved the picture in My Photos.")
                SolidButton("Show it now", controller::showNow, Modifier.fillMaxWidth())
            }

            is SendState.Selecting -> {
                StepProgress(current = SendStep.Showing.ordinal, steps = SendStep.entries.size)
                Waiting("Asking the TV to show it...")
            }

            is SendState.Shown -> {
                StepProgress(current = SendStep.entries.size, steps = SendStep.entries.size)
                val text = if (send.confirmed) {
                    "The TV is showing the picture."
                } else {
                    "Sent. The TV did not confirm, which some models never do; check the screen."
                }
                InfoBanner(StatusTone.Ok, DesignIcons.Check, text, title = "Done")
                OutlineButton("Send it again", { controller.send(image) }, Modifier.fillMaxWidth())
            }

            is SendState.Failed -> SendFailure(image, send, controller)
        }
    }
}

@Composable
private fun SendProgress(send: SendState.Uploading) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        StepProgress(current = send.step.ordinal, steps = SendStep.entries.size)
        val caption = when (send.step) {
            SendStep.Preparing -> "Waiting for the TV to get ready"
            SendStep.Transferring -> "Sending ${((send.fraction ?: 0f) * PERCENT).toInt()}%"
            SendStep.Confirming -> "Waiting for the TV to confirm"
            SendStep.Showing -> "Showing"
        }
        MeterBar(caption = caption, fraction = send.fraction)
    }
}

@Composable
private fun SendFailure(image: ExportedImage, send: SendState.Failed, controller: TvController) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        val failedAt = if (send.contentId != null) SendStep.Showing.ordinal else SendStep.Transferring.ordinal
        StepProgress(current = failedAt, steps = SendStep.entries.size, failedAt = failedAt)
        InfoBanner(
            tone = StatusTone.Danger,
            icon = DesignIcons.Warning,
            title = if (send.contentId != null) "Could not show it" else "Could not send",
            text = send.message,
        )
        if (send.contentId != null) {
            SolidButton("Try showing it again", controller::showNow, Modifier.fillMaxWidth())
        } else {
            SolidButton("Try again", { controller.send(image) }, Modifier.fillMaxWidth())
        }
    }
}

private const val PERCENT = 100
private const val BYTES_PER_KB = 1024.0
private const val TENTHS = 10

private fun formatSize(bytes: Long): String {
    val megabytes = bytes / BYTES_PER_KB / BYTES_PER_KB
    return if (megabytes >= 1) {
        "${(megabytes * TENTHS).toInt() / TENTHS.toDouble()} MB"
    } else {
        "${(bytes / BYTES_PER_KB).toInt()} KB"
    }
}
