package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.data.FactList
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.kit.BusyMessage
import com.mena97villalobos.theframer.kit.PANEL_ASPECT

/** The exported JPEG, its size, and what to do with it next. */
@Composable
internal fun ExportResult(
    exported: ExportedImage,
    preview: ImageBitmap,
    frameMaxHeight: Dp,
    save: SavePhase,
    onSendToTv: () -> Unit,
    onSave: () -> Unit,
    onAdjust: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            bitmap = preview,
            contentDescription = "The exported picture",
            modifier = Modifier.widthIn(max = frameMaxHeight * PANEL_ASPECT).fillMaxWidth().aspectRatio(PANEL_ASPECT),
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High,
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(DesignSpace.s16),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            SectionCard(modifier = Modifier.fillMaxWidth()) {
                FactList(modifier = Modifier.padding(DesignSpace.s16)) {
                    Fact(label = "Size", value = sizeLabel(exported.width, exported.height), mono = true)
                    Fact(label = "File", value = formatFileSize(exported.sizeBytes), mono = true)
                }
            }
            exported.credit?.let { CreditCard(credit = it) }
            SolidButton(text = "Send to TV", onClick = onSendToTv, modifier = Modifier.fillMaxWidth())
            when (save) {
                SavePhase.Saving -> BusyMessage(text = "Saving to Photos", modifier = Modifier.fillMaxWidth())

                SavePhase.Saved -> InfoBanner(
                    tone = StatusTone.Ok,
                    icon = DesignIcons.Check,
                    text = "Saved to Photos, in Pictures/TheFramer.",
                )

                else -> OutlineButton(text = "Save to Photos", onClick = onSave, modifier = Modifier.fillMaxWidth())
            }
            if (save is SavePhase.Failed) {
                InfoBanner(
                    tone = StatusTone.Danger,
                    icon = DesignIcons.Warning,
                    text = save.message,
                    title = "Could not save to Photos",
                )
            }
            TextActionButton(text = "Adjust again", onClick = onAdjust, modifier = Modifier.fillMaxWidth())
        }
    }
}
