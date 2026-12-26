package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.core.shimmer
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.FramePanel
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.OWN_PHOTO_TITLE
import com.mena97villalobos.theframer.core.shownTitle
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.Toasts
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter
import com.mena97villalobos.theframer.send.SendRequest
import kotlinx.coroutines.launch

/** How much of the top bar on a wide screen its two buttons take in large text: they need all they can get. */
private const val LARGE_BAR_BUTTONS = 0.75f

/**
 * Choose which part of [source] the TV shows, and a margin around it, then send it or save it to Photos. What the user
 * did to the picture survives rotation and, under a saveable state holder, a trip to another screen. [thumbnail], a
 * small copy of the picture when there is one, stands in while the full picture is on its way. [kept] is the
 * [ExportedImage.adjustment] of an export of it: the picture then opens turned, cropped and framed as it is there.
 */
@Composable
internal fun FitEditorScreen(
    source: ImageSource,
    exports: ExportLibrary,
    lastMargin: LastMargin,
    palette: MarginPalette,
    toasts: Toasts,
    onSend: (SendRequest) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: String? = null,
    kept: String? = null,
) {
    val editor = rememberSaveable(source, saver = FitEditor.saver(source)) { FitEditor(source) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(editor, attempt) { editor.open(kept?.let(ExportedPart::decode)) }
    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight
        val windowWidth = maxWidth
        val image = (editor.opening as? Opening.Done)?.image
        val hasActions = editor.opening !is Opening.Failed
        var isSaving by remember { mutableStateOf(false) }
        val actions = @Composable { slot: Modifier ->
            EditorActions(
                enabled = image != null && !isSaving,
                isSaving = isSaving,
                onSend = { image?.let { onSend(editor.sendRequest(it, exports)) } },
                onSave = {
                    image?.let {
                        isSaving = true
                        editor.saveToPhotos(it, exports, toasts, onEnd = { isSaving = false })
                    }
                },
                modifier = slot,
            )
        }
        ScreenScaffold(
            topBar = {
                TopBar(
                    title = "Adjust",
                    navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
                    // A wide screen is low: under the tools, the buttons would push those out of sight.
                    actions = if (wide && hasActions) {
                        { actions(barButtons(windowWidth)) }
                    } else {
                        null
                    },
                )
            },
            bottomBar = if (wide || !hasActions) {
                null
            } else {
                { actions(Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12)) }
            },
        ) {
            when (val opening = editor.opening) {
                is Opening.Running -> EditorPanes(
                    wide = wide,
                    frameSide = frameSide(editor.margin),
                    stage = { slot ->
                        OpeningStage(
                            // The small copy is of the picture without a margin.
                            thumbnail = thumbnail.takeIf { editor.margin == null },
                            modifier = slot.padding(horizontal = frameSide(editor.margin)),
                        )
                    },
                    tools = { OpeningTools(source, opening.share, editor.margin, lastMargin.margin, palette) },
                )

                is Opening.Failed -> OpeningFailed(opening.reason, onRetry = { attempt++ }, onBack = onBack)

                is Opening.Done -> OpenEditor(
                    editor = editor,
                    image = opening.image,
                    lastMargin = lastMargin,
                    palette = palette,
                    onBack = onBack,
                    wide = wide,
                    enabled = !isSaving,
                )
            }
        }
    }
}

/** The buttons in the bar of a wide screen of [windowWidth]: as wide as the tools under them, in all but large text. */
@Composable
private fun barButtons(windowWidth: Dp): Modifier = if (largeText) {
    Modifier.fillMaxWidth(LARGE_BAR_BUTTONS)
} else {
    Modifier.width(toolsWidth(windowWidth) - screenGutter * 2)
}

/** The crop frame and its tools, for a picture that is open. */
@Composable
private fun OpenEditor(
    editor: FitEditor,
    image: LoadedImage,
    lastMargin: LastMargin,
    palette: MarginPalette,
    onBack: () -> Unit,
    wide: Boolean,
    enabled: Boolean,
) {
    val scope = rememberCoroutineScope()
    val geometry = editor.geometryOf(image)
    val crop = { editor.cropOf(image) }
    val moveCrop: (CropState) -> Unit = { editor.moveCrop(image, it) }
    val fillOpening = { moveCrop(geometry.justFilling(crop())) }
    val reset: () -> Unit = {
        lastMargin.keep(gets = null, had = editor.margin)
        scope.launch { editor.reset() }
    }
    EditorPanes(
        wide = wide,
        frameSide = frameSide(editor.margin),
        stage = { slot ->
            CropStage(
                image = image,
                geometry = geometry,
                crop = crop,
                margin = editor.margin,
                onCropChange = moveCrop,
                // From the whole picture to even margins, and from anywhere else back to it.
                onFit = {
                    if (geometry.margin > 0 && geometry.showsWhole(crop())) fillOpening() else editor.startCropAgain()
                },
                onReset = reset,
                onBack = onBack,
                enabled = enabled,
                modifier = slot,
            )
        },
        tools = {
            Column {
                CropTools(
                    geometry = geometry,
                    state = crop(),
                    onCropChange = moveCrop,
                    onRotate = { scope.launch { editor.turnRight() } },
                    onReset = reset,
                    enabled = enabled,
                    canReset = !editor.isUntouched,
                    head = { line ->
                        if (editor.margin == null) {
                            NoteLine(geometry.noteAt(crop(), editor.isUntouched), line)
                        } else {
                            FramingChoice(geometry, crop(), editor::startCropAgain, fillOpening, enabled, line)
                        }
                    },
                )
                MarginTools(
                    margin = editor.margin,
                    last = lastMargin.margin,
                    palette = palette,
                    onMarginChange = {
                        lastMargin.keep(gets = it, had = editor.margin)
                        editor.margin = it
                    },
                    enabled = enabled,
                )
            }
        },
    )
}

@Composable
private fun EditorActions(
    enabled: Boolean,
    isSaving: Boolean,
    onSend: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ButtonPair(
        firstLabel = "Send to TV",
        secondLabel = "Save to Photos",
        first = { label, slot -> SolidButton(label, onSend, slot, enabled = enabled) },
        second = { label, slot ->
            // The pair measures the longer label, so the buttons stay where they are while this one says Saving.
            OutlineButton(
                text = if (isSaving) "Saving" else label,
                onClick = onSave,
                modifier = slot,
                enabled = enabled,
                contentPadX = DesignSpace.s12,
            )
        },
        modifier = modifier,
    )
}

/** The frame while the picture is on its way: the small copy, or a quiet place for it. */
@Composable
private fun OpeningStage(thumbnail: String?, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        val frame = Modifier.aspectRatio(PANEL_ASPECT)
        if (thumbnail == null) {
            Box(frame.shimmer().fillMaxSize().background(LocalDesignColors.current.NeutralFill))
        } else {
            Picture(thumbnail, contentDescription = null, frame)
        }
    }
}

/** The tools before there is a picture: in their places, with how far the picture is over them. */
@Composable
private fun OpeningTools(
    source: ImageSource,
    share: Float?,
    margin: FrameMargin?,
    lastMargin: FrameMargin,
    palette: MarginPalette,
) {
    val nothing = remember { CropGeometry(FramePanel.WIDTH, FramePanel.HEIGHT) }
    val note = CropNote.Opening(
        caption = if (source is ImageSource.Remote) "Getting the full picture" else "Opening the photo",
        share = share,
    )
    Column {
        CropTools(
            geometry = nothing,
            state = nothing.initial(),
            onCropChange = {},
            onRotate = {},
            onReset = {},
            enabled = false,
            canReset = false,
            head = { line -> NoteLine(note, line) },
        )
        MarginTools(margin = margin, last = lastMargin, palette = palette, onMarginChange = {}, enabled = false)
    }
}

@Composable
private fun OpeningFailed(reason: String, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = screenGutter, vertical = DesignSpace.s16)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        EmptyState(
            title = "Could not open this picture",
            body = reason,
            primaryLabel = "Try again",
            onPrimary = onRetry,
            secondaryLabel = "Go back",
            onSecondary = onBack,
        )
    }
}

/** The crop as it is now, in its margin, without holding on to the open picture. */
internal fun FitEditor.pictureCrop(image: LoadedImage): PictureCrop {
    val geometry = geometryOf(image)
    val state = cropOf(image)
    val rect = geometry.cropRect(state)
    return PictureCrop(
        original = image.original,
        rect = rect,
        isDefault = turns == 0 && margin == null && rect == geometry.cropRect(geometry.initial()),
        margin = margin?.let { geometry.painted(state, it.argb) },
        state = state.takeIf { margin != null },
    )
}

private fun FitEditor.sendRequest(image: LoadedImage, exports: ExportLibrary): SendRequest {
    val crop = pictureCrop(image)
    val title = crop.original.source.credit?.let { shownTitle(it.title) } ?: OWN_PHOTO_TITLE
    return SendRequest(title, preview = image.cropPreview(crop)) { exports.fileFor(crop) }
}

/** Saves the crop as it is now, also when the editor is closed meanwhile; the toast says how it went. */
private fun FitEditor.saveToPhotos(image: LoadedImage, exports: ExportLibrary, toasts: Toasts, onEnd: () -> Unit) {
    val crop = pictureCrop(image)
    exports.keepGoing {
        catchingFailure { saveToPhotos(exports.fileFor(crop)) }
            .onSuccess { toasts.show("Saved to Photos, in the album TheFramer") }
            .onFailure { toasts.show(it.message ?: "Photos did not accept the picture. Try again.") }
        onEnd()
    }
}
