package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.tv.TvLink
import kotlinx.coroutines.launch

/** The largest share of the screen height the crop frame may take, so the buttons stay reachable in landscape. */
private const val FRAME_MAX_HEIGHT_FRACTION = 0.6f

private sealed interface LoadPhase {
    data object Loading : LoadPhase

    data class Failed(val message: String) : LoadPhase

    class Ready(val image: LoadedImage) : LoadPhase
}

/**
 * Crop, pan and zoom [source] to the Frame's 16:9 panel and export a 3840 x 2160 JPEG. The crop, the export and
 * whether its result is showing survive rotation and, under a saveable state holder, navigation away and back.
 */
@Composable
fun FitEditorScreen(
    source: ImageSource,
    exports: ExportLibrary,
    tv: TvLink,
    onBack: () -> Unit,
    onSendToTv: (ExportedImage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val credit = (source as? ImageSource.Remote)?.credit
    var attempt by remember { mutableIntStateOf(0) }
    var phase by remember(source) { mutableStateOf<LoadPhase>(LoadPhase.Loading) }
    var savedCrop by rememberSaveable(source, stateSaver = CropStateSaver) { mutableStateOf<CropState?>(null) }
    var exported by rememberSaveable(source, stateSaver = exportedImageSaver(credit)) {
        mutableStateOf<ExportedImage?>(null)
    }
    LaunchedEffect(source, attempt) {
        phase = LoadPhase.Loading
        phase = catchingFailure { loadImage(source) }.fold(
            onSuccess = { LoadPhase.Ready(it) },
            onFailure = { LoadPhase.Failed(it.message ?: "Something went wrong while opening it.") },
        )
    }
    ScreenScaffold(
        modifier = modifier,
        topBar = { TopBar(title = "Fit to Frame", navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
    ) {
        when (val current = phase) {
            LoadPhase.Loading -> BusyMessage(text = "Opening the picture", modifier = Modifier.fillMaxSize())

            is LoadPhase.Failed -> Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                EmptyState(
                    title = "Could not open this picture",
                    body = current.message,
                    primaryLabel = "Try again",
                    onPrimary = { attempt++ },
                    secondaryLabel = "Go back",
                    onSecondary = onBack,
                )
            }

            is LoadPhase.Ready -> FitWorkspace(
                image = current.image,
                credit = credit,
                crop = { savedCrop },
                onCropChange = { savedCrop = it },
                exported = exported,
                onExportChange = {
                    exported = it
                    exports.refresh()
                },
                onSendToTv = onSendToTv,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The editor and, once [exported] is set, its result, for one opened picture. [crop] is null until the picture is
 * first moved, which means the centred cover crop.
 */
@Composable
private fun FitWorkspace(
    image: LoadedImage,
    credit: ArtworkCredit?,
    crop: () -> CropState?,
    onCropChange: (CropState) -> Unit,
    exported: ExportedImage?,
    onExportChange: (ExportedImage?) -> Unit,
    onSendToTv: (ExportedImage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val geometry = remember(image) { CropGeometry(image.width, image.height) }
    val currentCrop = { crop()?.let(geometry::clamp) ?: geometry.initial() }
    var export by remember(image) { mutableStateOf<ExportPhase>(ExportPhase.Idle) }
    var save by remember(exported) { mutableStateOf<SavePhase>(SavePhase.Idle) }
    var preview by remember(exported) { mutableStateOf<ImageBitmap?>(null) }
    val currentOnExportChange by rememberUpdatedState(onExportChange)
    val scope = rememberCoroutineScope()
    LaunchedEffect(exported) {
        val file = exported ?: return@LaunchedEffect
        catchingFailure { loadExportPreview(file) }
            .onSuccess { preview = it }
            .onFailure {
                export = ExportPhase.Failed("The last export is gone; export it again.")
                currentOnExportChange(null)
            }
    }

    BoxWithConstraints(modifier = modifier) {
        val frameMaxHeight = maxHeight * FRAME_MAX_HEIGHT_FRACTION
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shown = preview
            when {
                exported != null && shown == null -> BusyMessage(
                    text = "Opening the export",
                    modifier = Modifier.fillMaxWidth(),
                )

                exported != null && shown != null -> ExportResult(
                    exported = exported,
                    preview = shown,
                    frameMaxHeight = frameMaxHeight,
                    save = save,
                    onSendToTv = { onSendToTv(exported) },
                    onSave = {
                        save = SavePhase.Saving
                        scope.launch {
                            save = catchingFailure { saveToPhotos(exported) }.fold(
                                onSuccess = { SavePhase.Saved },
                                onFailure = { SavePhase.Failed(it.message ?: "Photos did not accept the picture.") },
                            )
                        }
                    },
                    onAdjust = { onExportChange(null) },
                )

                else -> CropEditor(
                    image = image,
                    geometry = geometry,
                    frameMaxHeight = frameMaxHeight,
                    crop = currentCrop,
                    onCropChange = onCropChange,
                    credit = credit,
                    export = export,
                    onExport = {
                        val rect = geometry.cropRect(currentCrop())
                        export = ExportPhase.Running
                        scope.launch {
                            catchingFailure { exportCrop(image, rect, credit) }.fold(
                                onSuccess = {
                                    export = ExportPhase.Idle
                                    currentOnExportChange(it)
                                },
                                onFailure = { export = ExportPhase.Failed(it.message ?: "The export did not finish.") },
                            )
                        }
                    },
                )
            }
        }
    }
}

/** A spinner with a short line under it, centred in the space it is given. */
@Composable
internal fun BusyMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(DesignSpace.s16),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            LoadingSpinner(contentDescription = null, size = DesignIconSize.bar)
            SectionBlurb(text = text, modifier = Modifier.fillMaxWidth())
        }
    }
}
