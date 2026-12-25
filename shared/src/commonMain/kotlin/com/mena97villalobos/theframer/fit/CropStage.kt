package com.mena97villalobos.theframer.fit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignMotion
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** How much of the ground lies over the picture around the frame while it shows. */
private const val DIMMED = 0.65f

/** How far a screen reader's move goes, as a share of the crop. */
private const val MOVE_STEP = 0.1

/** How much one tap on a zoom button does. */
internal const val ZOOM_STEP = 1.25

/** "Zoom 1.5", as the frame and the slider say it. */
internal fun zoomLabel(state: CropState): String = "Zoom ${oneDecimal(state.zoom)}"

/**
 * The TV's 16:9 frame, as large as the space allows, with the crop of [image] in it. Dragging, pinching and a double
 * tap, which fits the picture again ([onFit]), work on the whole stage: that is more room for two fingers than the
 * frame. While the user moves the picture, or [showRest] says so, what lies outside the crop shows dimmed around it.
 *
 * [crop] is read at gesture and draw time, so fast gestures never work from a stale state and recompose nothing.
 */
@Composable
internal fun CropStage(
    image: LoadedImage,
    crop: () -> CropState,
    onCropChange: (CropState) -> Unit,
    onFit: () -> Unit,
    onReset: () -> Unit,
    enabled: Boolean,
    showRest: Boolean,
    modifier: Modifier = Modifier,
) {
    val geometry = image.geometry
    val ground = LocalDesignColors.current.ScreenBg
    var isMoving by remember { mutableStateOf(false) }
    val rest by animateFloatAsState(
        targetValue = if (enabled && (isMoving || showRest)) 1f else 0f,
        animationSpec = DesignMotion.standard(),
        label = "rest of the picture",
    )
    val gestures = if (enabled) {
        Modifier.cropGestures(geometry, crop, onCropChange, onFit, onMove = { isMoving = it })
    } else {
        Modifier
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val frameWidth = minOf(maxWidth, maxHeight * PANEL_ASPECT)
        Canvas(Modifier.fillMaxSize().clipToBounds().then(gestures)) {
            val frame = frameIn(size)
            if (rest > 0f) {
                drawCrop(image, crop(), frame)
                clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
                    drawRect(ground, alpha = 1f - (1f - DIMMED) * rest)
                }
            } else {
                clipRect(frame.left, frame.top, frame.right, frame.bottom) { drawCrop(image, crop(), frame) }
            }
        }
        // The picture is drawn on the whole stage; this is the frame a screen reader finds.
        Box(
            Modifier.width(frameWidth).aspectRatio(PANEL_ASPECT).keepsEdgeDrags().semantics {
                contentDescription = "Preview of the TV screen. Drag to move, pinch or use the zoom buttons."
                stateDescription = zoomLabel(crop())
                if (enabled) customActions = cropActions(geometry, crop, onCropChange, onReset)
            },
        )
    }
}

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
        action("Move left") { geometry.move(it, across = -MOVE_STEP, down = 0.0) },
        action("Move right") { geometry.move(it, across = MOVE_STEP, down = 0.0) },
        action("Move up") { geometry.move(it, across = 0.0, down = -MOVE_STEP) },
        action("Move down") { geometry.move(it, across = 0.0, down = MOVE_STEP) },
        CustomAccessibilityAction("Reset") {
            onReset()
            true
        },
    )
}

/** The frame in a stage of [stage] pixels: 16:9, centred, on whole pixels so that its edges stay sharp. */
private fun frameIn(stage: Size): Rect {
    val width = min(stage.width, stage.height * PANEL_ASPECT).roundToInt()
    val height = min((width / PANEL_ASPECT).roundToInt(), stage.height.toInt())
    val left = ((stage.width - width) / 2).roundToInt().toFloat()
    val top = ((stage.height - height) / 2).roundToInt().toFloat()
    return Rect(left, top, left + width, top + height)
}

/** Draws the whole preview, placed so that the crop at [state] fills [frame] exactly. */
private fun DrawScope.drawCrop(image: LoadedImage, state: CropState, frame: Rect) {
    val geometry = image.geometry
    val perSource = frame.width / geometry.cropWidth(state)
    // Floor the start and ceil the end so rounding never leaves a strip of background at an edge.
    val left = frame.left - geometry.cropLeft(state) * perSource
    val top = frame.top - geometry.cropTop(state) * perSource
    val x0 = floor(left).toInt()
    val y0 = floor(top).toInt()
    val x1 = ceil(left + geometry.imageWidth * perSource).toInt()
    val y1 = ceil(top + geometry.imageHeight * perSource).toInt()
    drawImage(
        image = image.preview,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.preview.width, image.preview.height),
        dstOffset = IntOffset(x0, y0),
        dstSize = IntSize(x1 - x0, y1 - y0),
        filterQuality = FilterQuality.High,
    )
}

/** Turns pinch, drag and double tap into crop changes; [onMove] says when a drag or pinch begins and ends. */
@Composable
private fun Modifier.cropGestures(
    geometry: CropGeometry,
    crop: () -> CropState,
    onCropChange: (CropState) -> Unit,
    onFit: () -> Unit,
    onMove: (Boolean) -> Unit,
): Modifier {
    val currentCrop by rememberUpdatedState(crop)
    val currentOnCropChange by rememberUpdatedState(onCropChange)
    val currentOnFit by rememberUpdatedState(onFit)
    val currentOnMove by rememberUpdatedState(onMove)
    return this
        .pointerInput(geometry) {
            awaitEachGesture {
                try {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                } finally {
                    currentOnMove(false)
                }
            }
        }
        .pointerInput(geometry) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val frame = frameIn(Size(size.width.toFloat(), size.height.toFloat()))
                currentOnMove(true)
                currentOnCropChange(
                    geometry.transform(
                        state = currentCrop(),
                        centroidX = (centroid.x - frame.left).toDouble(),
                        centroidY = (centroid.y - frame.top).toDouble(),
                        panX = pan.x.toDouble(),
                        panY = pan.y.toDouble(),
                        factor = zoom.toDouble(),
                        frameWidth = frame.width.toDouble(),
                    ),
                )
            }
        }
        .pointerInput(geometry) { detectTapGestures(onDoubleTap = { currentOnFit() }) }
}
