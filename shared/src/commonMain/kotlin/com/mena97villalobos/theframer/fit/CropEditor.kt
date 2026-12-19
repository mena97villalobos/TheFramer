package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.MonoLabel
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.data.FactList
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.theme.monoStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.FramePanel
import kotlin.math.ceil
import kotlin.math.floor

/** The panel's width over its height, for aspect-locked frames. */
internal const val PANEL_ASPECT = FramePanel.WIDTH.toFloat() / FramePanel.HEIGHT

/** "3840 × 2160", the panel size as the UI writes it. */
internal val PANEL_SIZE_LABEL = sizeLabel(FramePanel.WIDTH, FramePanel.HEIGHT)

/** A pixel size as the UI writes it. */
internal fun sizeLabel(width: Int, height: Int): String = "$width × $height"

/** Where the export of the current crop stands. */
internal sealed interface ExportPhase {
    data object Idle : ExportPhase

    data object Running : ExportPhase

    data class Failed(val message: String) : ExportPhase
}

/** Where saving the export to Photos stands. */
internal sealed interface SavePhase {
    data object Idle : SavePhase

    data object Saving : SavePhase

    data object Saved : SavePhase

    data class Failed(val message: String) : SavePhase
}

/** The crop frame, what the crop will give, the artwork's credit and the export button. */
@Composable
internal fun CropEditor(
    image: LoadedImage,
    geometry: CropGeometry,
    frameMaxHeight: Dp,
    crop: () -> CropState,
    onCropChange: (CropState) -> Unit,
    credit: ArtworkCredit?,
    export: ExportPhase,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rect = geometry.cropRect(crop())
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        CropFrame(
            image = image,
            geometry = geometry,
            crop = crop,
            onCropChange = onCropChange,
            modifier = Modifier.widthIn(max = frameMaxHeight * PANEL_ASPECT).fillMaxWidth(),
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(DesignSpace.s16),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            SectionBlurb(text = "Pinch to zoom, drag to move, double-tap to fill the frame again.", subdued = true)
            BasicText(
                text = "Crop ${sizeLabel(rect.width, rect.height)} px, exported at $PANEL_SIZE_LABEL",
                style = monoStyle(size = DesignTypeScale.bodySmall, color = LocalDesignColors.current.TextMuted),
            )
            if (rect.width < FramePanel.WIDTH) {
                val advice = if (crop().zoom > 1.0) "Zoom out for a sharper result." else "A larger picture is sharper."
                InfoBanner(
                    tone = StatusTone.Warn,
                    icon = DesignIcons.Warning,
                    text = "This crop has fewer pixels than the TV, so the export is enlarged. $advice",
                )
            }
            if (credit != null) CreditCard(credit = credit)
            when (export) {
                ExportPhase.Running -> BusyMessage(
                    text = "Exporting $PANEL_SIZE_LABEL",
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> SolidButton(
                    text = "Export $PANEL_SIZE_LABEL",
                    onClick = onExport,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (export is ExportPhase.Failed) {
                InfoBanner(
                    tone = StatusTone.Danger,
                    icon = DesignIcons.Warning,
                    text = export.message,
                    title = "The export failed",
                )
            }
        }
    }
}

/**
 * The 16:9 frame: draws the preview so the current crop fills it exactly, and turns pinch, drag and double-tap into
 * crop changes. [crop] is read at gesture and draw time so fast gestures never work from a stale state.
 */
@Composable
private fun CropFrame(
    image: LoadedImage,
    geometry: CropGeometry,
    crop: () -> CropState,
    onCropChange: (CropState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCrop by rememberUpdatedState(crop)
    val currentOnCropChange by rememberUpdatedState(onCropChange)
    Canvas(
        modifier = modifier
            .aspectRatio(PANEL_ASPECT)
            .clipToBounds()
            .background(LocalDesignColors.current.NeutralFill)
            .semantics { contentDescription = "Picture in the TV frame. Pinch to zoom, drag to move." }
            .pointerInput(geometry) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val next = geometry.transform(
                        state = currentCrop(),
                        centroidX = centroid.x.toDouble(),
                        centroidY = centroid.y.toDouble(),
                        panX = pan.x.toDouble(),
                        panY = pan.y.toDouble(),
                        factor = zoom.toDouble(),
                        frameWidth = size.width.toDouble(),
                    )
                    currentOnCropChange(next)
                }
            }
            .pointerInput(geometry) {
                detectTapGestures(onDoubleTap = { currentOnCropChange(geometry.initial()) })
            },
    ) {
        val state = crop()
        val preview = image.preview
        val previewPerSource = preview.width.toDouble() / image.width
        val screenPerPreview = size.width / (geometry.cropWidth(state) * previewPerSource)
        // Floor the start and ceil the end so rounding never leaves a strip of background at an edge.
        val left = -geometry.cropLeft(state) * previewPerSource * screenPerPreview
        val top = -geometry.cropTop(state) * previewPerSource * screenPerPreview
        val x0 = floor(left).toInt()
        val y0 = floor(top).toInt()
        val x1 = ceil(left + preview.width * screenPerPreview).toInt()
        val y1 = ceil(top + preview.height * screenPerPreview).toInt()
        drawImage(
            image = preview,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(preview.width, preview.height),
            dstOffset = IntOffset(x0, y0),
            dstSize = IntSize(x1 - x0, y1 - y0),
            filterQuality = FilterQuality.High,
        )
    }
}

/** Title, artist, date, source and license of a public-domain artwork. */
@Composable
internal fun CreditCard(credit: ArtworkCredit, modifier: Modifier = Modifier) {
    SectionCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(DesignSpace.s16),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            MonoLabel(text = "ARTWORK")
            FactList {
                Fact(label = "Title", value = credit.title)
                Fact(label = "Artist", value = credit.artist)
                if (credit.date.isNotBlank()) Fact(label = "Date", value = credit.date)
                Fact(label = "Source", value = credit.source)
                Fact(label = "License", value = credit.license)
            }
        }
    }
}
