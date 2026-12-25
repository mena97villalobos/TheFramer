package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val FULL_TURN = 4
private const val NOT_OPENED = "This file is not a picture the phone can open."

/** Where opening a picture stands. */
internal sealed interface Opening {
    /** Under way; [share] is how much of the download has arrived, null while nobody can say. */
    data class Running(val share: Float? = null) : Opening

    /** It did not open; [reason] is a sentence for the user. */
    data class Failed(val reason: String) : Opening

    class Done(val image: LoadedImage) : Opening
}

/** Opens a picture, reporting how much of it has arrived. */
internal typealias PictureLoader = suspend (ImageSource, (Float) -> Unit) -> LoadedImage

/**
 * One picture in the editor: opening it, turning it, and where its crop is. [turns] and [crop] are what the user did to
 * it; they are saved when the screen goes away, and the picture is opened again.
 */
@Stable
internal class FitEditor(
    private val source: ImageSource,
    turns: Int = 0,
    crop: CropState? = null,
    private val load: PictureLoader = ::loadImage,
    private val turn: suspend (LoadedImage) -> LoadedImage = { it.turnedRight() },
) {
    /** Where opening the picture stands. */
    var opening: Opening by mutableStateOf(Opening.Running())
        private set

    /** Quarter turns to the right since the picture was opened. */
    var turns: Int by mutableIntStateOf(turns)
        private set

    /** Where the user moved the crop to; null until then, and after a reset, which means the default crop. */
    var crop: CropState? by mutableStateOf(crop)

    private val turning = Mutex()

    /** Opens the picture, turned as the user left it. */
    suspend fun open() {
        opening = Opening.Running()
        opening = catchingFailure {
            var image = load(source) { share -> opening = Opening.Running(share) }
            repeat(turns) { image = turn(image) }
            image
        }.fold(onSuccess = { Opening.Done(it) }, onFailure = ::failed)
    }

    /** Whether the picture is as it opened. */
    val isUntouched: Boolean get() = turns == 0 && crop == null

    /** Turns the picture a quarter to the right. The crop starts again: another part of the picture fits the TV now. */
    suspend fun turnRight() = turning.withLock { turnBy(1) }

    /** Makes the picture as it opened again: its turns are undone, and the crop is the default one. */
    suspend fun reset() = turning.withLock { turnBy((FULL_TURN - turns) % FULL_TURN) }

    private suspend fun turnBy(quarters: Int) {
        val image = (opening as? Opening.Done)?.image ?: return
        catchingFailure { (0 until quarters).fold(image) { turned, _ -> turn(turned) } }
            .onSuccess {
                opening = Opening.Done(it)
                turns = (turns + quarters) % FULL_TURN
                crop = null
            }
            .onFailure { opening = failed(it) }
    }

    private fun failed(failure: Throwable) = Opening.Failed((failure as? PictureProblem)?.message ?: NOT_OPENED)

    internal companion object {
        /** Saves what the user did to the picture from [source]. */
        fun saver(source: ImageSource): Saver<FitEditor, Any> = Saver(
            save = { editor ->
                val crop = editor.crop
                listOf(editor.turns) + listOfNotNull(crop?.zoom, crop?.centerX, crop?.centerY)
            },
            restore = { saved ->
                val values = saved as List<*>
                val crop = values.drop(1).map { it as Double }
                FitEditor(
                    source = source,
                    turns = values.first() as Int,
                    crop = if (crop.isEmpty()) null else CropState(crop[0], crop[1], crop[2]),
                )
            },
        )
    }
}
