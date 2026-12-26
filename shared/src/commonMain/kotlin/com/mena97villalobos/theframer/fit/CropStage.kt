package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignStroke
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.screenGutter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** How much of the ground lies over the picture around the frame. */
private const val DIMMED = 0.65f

/** How much one tap on a zoom button does. */
internal const val ZOOM_STEP = 1.25

/** "Zoom 1.5", as the frame and the slider say it; with a margin, also what the picture looks like at the two stops. */
internal fun CropGeometry.zoomLabel(state: CropState): String = when {
    margin > 0 && place(state) == opening && state.zoom <= fillZoom -> "Even margins"
    margin > 0 && showsWhole(state) -> "Whole picture"
    else -> "Zoom ${oneDecimal(state.zoom)}"
}

/**
 * The TV's 16:9 frame, as large as the space allows, with the crop of [image] in it. Dragging, pinching and a double
 * tap ([onFit]) work on the whole stage: that is more room for two fingers than the frame. What the TV cuts off shows
 * dimmed around the frame, so that one sees what there is to move to.
 *
 * With a [margin] the frame is a little smaller, for its sides to be seen as well, and shows just what the TV will.
 *
 * [crop] is read at gesture and draw time, so fast gestures never work from a stale state and recompose nothing.
 * [onBack] is the system's Back; a drag of the picture from the edge of the screen is not, see [EdgeDragArea].
 */
@Composable
internal fun CropStage(
    image: LoadedImage,
    geometry: CropGeometry,
    crop: () -> CropState,
    margin: FrameMargin?,
    onCropChange: (CropState) -> Unit,
    onFit: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDesignColors.current
    val side = frameSide(margin)
    val gestures = if (enabled) Modifier.cropGestures(geometry, side, crop, onCropChange, onFit) else Modifier
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val frameWidth = minOf(maxWidth - side * 2, maxHeight * PANEL_ASPECT)
        Canvas(Modifier.fillMaxSize().clipToBounds().then(gestures)) {
            val frame = frameIn(size, side.toPx())
            if (margin == null) {
                drawCrop(image, geometry, crop(), frame)
                clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
                    drawRect(colors.ScreenBg, alpha = DIMMED)
                }
            } else {
                drawInMargin(image, geometry, crop(), frame, margin.colour)
                drawEdge(frame, colors.ControlBorder)
            }
        }
        // Beside the frame too, a drag at its height moves the picture.
        EdgeDragArea(onBack, Modifier.fillMaxWidth().height(frameWidth / PANEL_ASPECT))
        // The picture is drawn on the whole stage; this is the frame a screen reader finds.
        Box(
            Modifier.width(frameWidth).aspectRatio(PANEL_ASPECT).semantics {
                contentDescription = "Preview of the TV screen. Drag to move, pinch or use the zoom buttons."
                stateDescription = listOfNotNull(geometry.zoomLabel(crop()), margin?.spoken()).joinToString()
                if (enabled) customActions = cropActions(geometry, crop, onCropChange, onReset)
            },
        )
    }
}

/** What the frame keeps free at its sides: with a [margin], enough to see where the TV ends. */
@Composable
@ReadOnlyComposable
internal fun frameSide(margin: FrameMargin?): Dp = if (margin == null) 0.dp else screenGutter

/** "medium margin, navy". */
private fun FrameMargin.spoken(): String = "${width.label} margin, ${colour.label}".lowercase()

/** What the gestures do, for someone who cannot make them. */
private fun cropActions(
    geometry: CropGeometry,
    crop: () -> CropState,
    onCropChange: (CropState) -> Unit,
    onReset: () -> Unit,
): List<CustomAccessibilityAction> {
    fun action(label: String, next: (CropState) -> CropState) = CustomAccessibilityAction(label) {
        val state = crop()
        val changed = next(state)
        if (changed != state) onCropChange(changed)
        changed != state
    }
    return listOf(
        action("Zoom in") { geometry.zoomBy(it, ZOOM_STEP) },
        action("Zoom out") { geometry.zoomBy(it, 1 / ZOOM_STEP) },
        CustomAccessibilityAction("Reset") {
            onReset()
            true
        },
    ) + CropMove.entries.map { step -> action(step.label) { geometry.move(it, step) } }
}

/**
 * The frame in a stage of [stage] pixels, with at least [side] pixels at its sides: 16:9, centred, on whole pixels so
 * that its edges stay sharp.
 */
private fun frameIn(stage: Size, side: Float): Rect {
    val width = min(stage.width - 2 * side, stage.height * PANEL_ASPECT).roundToInt()
    val height = min((width / PANEL_ASPECT).roundToInt(), stage.height.toInt())
    val left = ((stage.width - width) / 2).roundToInt().toFloat()
    val top = ((stage.height - height) / 2).roundToInt().toFloat()
    return Rect(left, top, left + width, top + height)
}

/** Where [part] of the panel lies when this is all of it. */
internal fun Rect.partOf(part: PixelRect): Rect {
    val scale = width / WholePanel.width
    return Rect(
        left = left + part.left * scale,
        top = top + part.top * scale,
        right = left + part.right * scale,
        bottom = top + part.bottom * scale,
    )
}

/** Draws the whole preview, placed so that the crop at [state] fills [opening] exactly. */
private fun DrawScope.drawCrop(image: LoadedImage, geometry: CropGeometry, state: CropState, opening: Rect) {
    val perSource = opening.width / geometry.cropWidth(state)
    // Floor the start and ceil the end so rounding never leaves a strip of background at an edge.
    val left = opening.left - geometry.cropLeft(state) * perSource
    val top = opening.top - geometry.cropTop(state) * perSource
    val x0 = floor(left).toInt()
    val y0 = floor(top).toInt()
    val x1 = ceil(left + geometry.imageWidth * perSource).toInt()
    val y1 = ceil(top + geometry.imageHeight * perSource).toInt()
    val copy = image.copyFor(x1 - x0)
    drawImage(
        image = copy,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(copy.width, copy.height),
        dstOffset = IntOffset(x0, y0),
        dstSize = IntSize(x1 - x0, y1 - y0),
        filterQuality = FilterQuality.High,
    )
}

/** Draws what the TV will show in [frame]: the margin in [colour], and the crop at [state] in its place. */
private fun DrawScope.drawInMargin(
    image: LoadedImage,
    geometry: CropGeometry,
    state: CropState,
    frame: Rect,
    colour: MarginColour,
) {
    val painted = geometry.painted(state, colour)
    painted.layers.forEach { layer ->
        val part = frame.partOf(layer.part)
        drawRect(Color(layer.argb), part.topLeft, part.size)
    }
    val place = frame.partOf(painted.place)
    clipRect(place.left, place.top, place.right, place.bottom) {
        drawCrop(image, geometry, state, frame.partOf(geometry.opening))
    }
}

/** A line in [color] just inside [frame]: a pale margin looks like the page around it. */
private fun DrawScope.drawEdge(frame: Rect, color: Color) {
    val line = DesignStroke.hairline.toPx()
    val inside = frame.deflate(line / 2)
    drawRect(color, inside.topLeft, inside.size, style = Stroke(line))
}

/** Turns pinch, drag and double tap into crop changes. */
@Composable
private fun Modifier.cropGestures(
    geometry: CropGeometry,
    side: Dp,
    crop: () -> CropState,
    onCropChange: (CropState) -> Unit,
    onFit: () -> Unit,
): Modifier {
    val currentCrop by rememberUpdatedState(crop)
    val currentOnCropChange by rememberUpdatedState(onCropChange)
    val currentOnFit by rememberUpdatedState(onFit)
    return this
        .pointerInput(geometry, side) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val frame = frameIn(Size(size.width.toFloat(), size.height.toFloat()), side.toPx())
                currentOnCropChange(geometry.followed(currentCrop(), frame, centroid, pan, zoom))
            }
        }
        .pointerInput(geometry) { detectTapGestures(onDoubleTap = { currentOnFit() }) }
}
