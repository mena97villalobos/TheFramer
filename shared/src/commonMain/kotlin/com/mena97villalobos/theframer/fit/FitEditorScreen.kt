package com.mena97villalobos.theframer.fit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.coroutines.launch

private sealed interface LoadPhase {
    data object Loading : LoadPhase

    data class Failed(val message: String) : LoadPhase

    class Ready(val image: LoadedImage) : LoadPhase
}

/** Crop, pan and zoom [source] to the Frame's 16:9 panel and export a 3840 x 2160 JPEG. */
@Composable
fun FitEditorScreen(
    source: ImageSource,
    onBack: () -> Unit,
    onSendToTv: (ExportedImage) -> Unit,
    modifier: Modifier = Modifier,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var phase by remember(source) { mutableStateOf<LoadPhase>(LoadPhase.Loading) }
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
                source = source,
                onSendToTv = onSendToTv,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The editor and, once exported, the result, for one opened picture. */
@Composable
private fun FitWorkspace(
    image: LoadedImage,
    source: ImageSource,
    onSendToTv: (ExportedImage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val geometry = remember(image) { CropGeometry(image.width, image.height) }
    var crop by remember(image) { mutableStateOf(geometry.initial()) }
    var export by remember(image) { mutableStateOf<ExportPhase>(ExportPhase.Idle) }
    var save by remember(image) { mutableStateOf<SavePhase>(SavePhase.Idle) }
    val scope = rememberCoroutineScope()
    val credit = (source as? ImageSource.Remote)?.credit

    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        when (val done = export) {
            is ExportPhase.Done -> ExportResult(
                exported = done.image,
                preview = done.preview,
                save = save,
                onSendToTv = { onSendToTv(done.image) },
                onSave = {
                    save = SavePhase.Saving
                    scope.launch {
                        save = catchingFailure { saveToPhotos(done.image) }.fold(
                            onSuccess = { SavePhase.Saved },
                            onFailure = { SavePhase.Failed(it.message ?: "Photos did not accept the picture.") },
                        )
                    }
                },
                onAdjust = {
                    export = ExportPhase.Idle
                    save = SavePhase.Idle
                },
            )

            else -> CropEditor(
                image = image,
                geometry = geometry,
                crop = { crop },
                onCropChange = { crop = it },
                credit = credit,
                export = export,
                onExport = {
                    val rect = geometry.cropRect(crop)
                    export = ExportPhase.Running
                    scope.launch {
                        export = catchingFailure {
                            val exported = exportCrop(image, rect, credit)
                            ExportPhase.Done(exported, loadExportPreview(exported))
                        }.getOrElse { ExportPhase.Failed(it.message ?: "The export did not finish.") }
                    }
                },
            )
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
