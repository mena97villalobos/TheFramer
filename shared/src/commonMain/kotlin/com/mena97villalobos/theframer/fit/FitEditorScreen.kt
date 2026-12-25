package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import com.mena97villalobos.theframer.kit.screenGutter
import com.mena97villalobos.theframer.send.SendRequest
import kotlinx.coroutines.launch

/**
 * Choose which part of [source] the TV shows, then send it or save it to Photos. What the user did to the picture
 * survives rotation and, under a saveable state holder, a trip to another screen. [thumbnail], a small copy of the
 * picture when there is one, stands in while the full picture is on its way.
 */
@Composable
internal fun FitEditorScreen(
    source: ImageSource,
    exports: ExportLibrary,
    toasts: Toasts,
    onSend: (SendRequest) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: String? = null,
) {
    val editor = rememberSaveable(source, saver = FitEditor.saver(source)) { FitEditor(source) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(editor, attempt) { editor.open() }
    BoxWithConstraints(modifier) {
        val wide = maxWidth > maxHeight
        val image = (editor.opening as? Opening.Done)?.image
        var isSaving by remember { mutableStateOf(false) }
        val actions = @Composable {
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
            )
        }
        ScreenScaffold(
            topBar = { TopBar(title = "Adjust", navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
            bottomBar = if (wide || editor.opening is Opening.Failed) {
                null
            } else {
                { actions() }
            },
        ) {
            when (val opening = editor.opening) {
                is Opening.Running -> EditorPanes(
                    wide = wide,
                    stage = { slot -> OpeningStage(thumbnail, slot) },
                    tools = { OpeningTools(source, opening.share) },
                    actions = actions,
                )

                is Opening.Failed -> OpeningFailed(opening.reason, onRetry = { attempt++ }, onBack = onBack)

                is Opening.Done -> OpenEditor(editor, opening.image, wide, enabled = !isSaving, actions = actions)
            }
        }
    }
}

/** The crop frame and its tools, for a picture that is open. */
@Composable
private fun OpenEditor(
    editor: FitEditor,
    image: LoadedImage,
    wide: Boolean,
    enabled: Boolean,
    actions: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val slides = remember { MutableInteractionSource() }
    val isSliding by slides.collectIsDraggedAsState()
    val crop = { editor.cropOf(image) }
    val reset: () -> Unit = { scope.launch { editor.reset() } }
    EditorPanes(
        wide = wide,
        stage = { slot ->
            CropStage(
                image = image,
                crop = crop,
                onCropChange = { editor.crop = it },
                onFit = { editor.crop = null },
                onReset = reset,
                enabled = enabled,
                showRest = isSliding,
                modifier = slot,
            )
        },
        tools = {
            CropTools(
                geometry = image.geometry,
                state = crop(),
                onCropChange = { editor.crop = it },
                onRotate = { scope.launch { editor.turnRight() } },
                onReset = reset,
                enabled = enabled,
                canReset = !editor.isUntouched,
                note = editor.noteFor(image),
                slides = slides,
            )
        },
        actions = actions,
    )
}

@Composable
private fun EditorActions(enabled: Boolean, isSaving: Boolean, onSend: () -> Unit, onSave: () -> Unit) {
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
        modifier = Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12),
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
private fun OpeningTools(source: ImageSource, share: Float?) {
    val nothing = remember { CropGeometry(FramePanel.WIDTH, FramePanel.HEIGHT) }
    CropTools(
        geometry = nothing,
        state = nothing.initial(),
        onCropChange = {},
        onRotate = {},
        onReset = {},
        enabled = false,
        canReset = false,
        note = CropNote.Opening(
            caption = if (source is ImageSource.Remote) "Getting the full picture" else "Opening the photo",
            share = share,
        ),
        slides = remember { MutableInteractionSource() },
    )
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

/** Where the crop of [image] is: where the user moved it, or the default. */
private fun FitEditor.cropOf(image: LoadedImage): CropState =
    crop?.let(image.geometry::clamp) ?: image.geometry.initial()

private fun FitEditor.noteFor(image: LoadedImage): CropNote {
    val state = cropOf(image)
    return when {
        image.geometry.isSoft(state) -> CropNote.Soft
        isUntouched && image.geometry.movesAt(state).isNotEmpty() -> CropNote.Movable
        else -> CropNote.None
    }
}

/** The crop as it is now, without holding on to the open picture. */
private fun FitEditor.pictureCrop(image: LoadedImage): PictureCrop {
    val rect = image.geometry.cropRect(cropOf(image))
    val isDefault = turns == 0 && rect == image.geometry.cropRect(image.geometry.initial())
    return PictureCrop(image.original, rect, isDefault)
}

private fun FitEditor.sendRequest(image: LoadedImage, exports: ExportLibrary): SendRequest {
    val crop = pictureCrop(image)
    val title = crop.original.source.credit?.let { shownTitle(it.title) } ?: OWN_PHOTO_TITLE
    return SendRequest(title, preview = image.cropPreview(crop.rect)) { exports.fileFor(crop) }
}

/** Saves the crop as it is now, also when the editor is closed meanwhile; the toast says how it went. */
private fun FitEditor.saveToPhotos(image: LoadedImage, exports: ExportLibrary, toasts: Toasts, onEnd: () -> Unit) {
    val crop = pictureCrop(image)
    exports.keepGoing {
        catchingFailure { saveToPhotos(exports.fileFor(crop)) }
            .onSuccess { toasts.show("Saved to Photos") }
            .onFailure { toasts.show(it.message ?: "Photos did not accept the picture. Try again.") }
        onEnd()
    }
}
