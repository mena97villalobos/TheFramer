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

/** Four quarter turns, after which a picture is as it was. */
internal const val FULL_TURN = 4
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

/** A crop the user made, and the width of the margin it was made in: what [state] shows depends on that. */
internal data class MadeCrop(val state: CropState, val madeIn: MarginWidth? = null)

/**
 * One picture in the editor: opening it, turning it, where its crop is and what margin it has. [turns], [crop] and
 * [margin] are what the user did to it; they are saved when the screen goes away, and the picture is opened again.
 */
@Stable
internal class FitEditor(
    private val source: ImageSource,
    turns: Int = 0,
    crop: MadeCrop? = null,
    margin: FrameMargin? = null,
    private var hasOpened: Boolean = false,
    private val load: PictureLoader = ::loadImage,
    private val turn: suspend (LoadedImage) -> LoadedImage = { it.turnedRight() },
) {
    /** Where opening the picture stands. */
    var opening: Opening by mutableStateOf(Opening.Running())
        private set

    /** Quarter turns to the right from how the file opens by itself. */
    var turns: Int by mutableIntStateOf(turns)
        private set

    /**
     * Where the user moved the crop to; null until then, and after a reset, which means the one the picture starts
     * with. It stays as it was made when the margin changes, so that trying other margins never costs it.
     */
    var crop: MadeCrop? by mutableStateOf(crop)
        private set

    /** The margin around the picture; null for none. */
    var margin: FrameMargin? by mutableStateOf(margin)

    private val turning = Mutex()

    /**
     * Opens the picture, turned as the user left it. The first time, one that was [kept] before opens as it was kept:
     * from then on, what the user does here counts.
     */
    suspend fun open(kept: ExportedPart? = null) {
        opening = Opening.Running()
        val start = kept?.takeUnless { hasOpened }
        // The margin at once: until the picture is here, a frame of the same size stands in for it.
        if (start != null) margin = start.frameMargin
        opening = catchingFailure {
            val image = load(source) { share -> opening = Opening.Running(share) }
            val opened = if (start == null) turned(image, turns) else asKept(image, start)
            hasOpened = true
            opened
        }.fold(onSuccess = { Opening.Done(it) }, onFailure = ::failed)
    }

    /** [image] turned as in [kept], and with its margin and its crop, unless it is another photo by now. */
    private suspend fun asKept(image: LoadedImage, kept: ExportedPart): LoadedImage {
        if (!kept.isOf(image.original)) {
            margin = null
            return turned(image, turns)
        }
        turns = kept.turnsFrom(image.original.orientation)
        return turned(image, turns).also { turned ->
            crop = kept.cropIn(geometryOf(turned))?.let { MadeCrop(it, margin?.width) }
        }
    }

    private suspend fun turned(image: LoadedImage, quarters: Int): LoadedImage =
        (0 until quarters).fold(image) { turned, _ -> turn(turned) }

    /** Whether nothing was done to the picture. One that was kept with a crop or a margin opens with them. */
    val isUntouched: Boolean get() = turns == 0 && crop == null && margin == null

    /** Where the crop of [image] can go, in the margin it has now. */
    fun geometryOf(image: LoadedImage): CropGeometry = image.geometryWith(margin?.width)

    /** Where the crop of [image] is, in the margin it has now: where the user moved it, or where it starts. */
    fun cropOf(image: LoadedImage): CropState {
        val geometry = geometryOf(image)
        val made = crop ?: return geometry.initial()
        return geometry.refit(made.state, from = image.geometryWith(made.madeIn))
    }

    /** Moves the crop of [image] to [state]. A move that leads nowhere leaves the picture as untouched as it was. */
    fun moveCrop(image: LoadedImage, state: CropState) {
        if (!state.isAt(cropOf(image))) crop = MadeCrop(state, margin?.width)
    }

    /** Puts the crop back to where it starts: with a margin, the whole picture. */
    fun startCropAgain() {
        crop = null
    }

    /** Turns the picture a quarter to the right. The crop starts again: another part of the picture fits the TV now. */
    suspend fun turnRight() = turning.withLock { turnBy(1) }

    /** Takes away the turns, the crop and the margin of the picture, also the ones it was kept with. */
    suspend fun reset() {
        val framed = margin
        turning.withLock {
            turnBy((FULL_TURN - turns) % FULL_TURN) {
                // All at once, and not a margin that was chosen while the picture was being turned.
                if (margin == framed) margin = null
            }
        }
    }

    /** Turns the picture by [quarters]; [alongWith] is what else changes in the same moment. */
    private suspend fun turnBy(quarters: Int, alongWith: () -> Unit = {}) {
        val image = (opening as? Opening.Done)?.image ?: return
        catchingFailure { turned(image, quarters) }
            .onSuccess {
                opening = Opening.Done(it)
                turns = (turns + quarters) % FULL_TURN
                crop = null
                alongWith()
            }
            .onFailure { opening = failed(it) }
    }

    private fun failed(failure: Throwable) = Opening.Failed((failure as? PictureProblem)?.message ?: NOT_OPENED)

    internal companion object {
        /**
         * Saves what the user did to the picture from [source]: one flat list of the turns, whether the picture was
         * open before, the three numbers of the crop if there is one, three names, which are the margin's width
         * and colour and the width the crop was made in, and what the margin's colour looks like. Android writes such a
         * list to its own storage, and ends an app that has anything but plain values in it. The list of version 0.2.0
         * has only the numbers.
         */
        fun saver(source: ImageSource): Saver<FitEditor, Any> = Saver(
            save = { editor ->
                val crop = editor.crop?.state
                val names = listOf(editor.margin?.width, editor.margin?.colour, editor.crop?.madeIn)
                listOf(editor.turns, editor.hasOpened) +
                    listOfNotNull(crop?.zoom, crop?.centerX, crop?.centerY) + names.map { it?.name.orEmpty() } +
                    listOfNotNull(editor.margin?.argb)
            },
            restore = { saved ->
                val values = saved as List<*>
                val names = values.filterIsInstance<String>()
                val margin = frameMargin(width = names.getOrNull(0), colour = names.getOrNull(1))
                // The turns are the first whole number.
                val argb = values.filterIsInstance<Int>().getOrNull(1)
                FitEditor(
                    source = source,
                    turns = values.first() as Int,
                    crop = madeCrop(values.filterIsInstance<Double>(), names.getOrNull(2)),
                    margin = if (argb != null) margin?.copy(argb = argb) else margin,
                    hasOpened = values.filterIsInstance<Boolean>().firstOrNull() ?: true,
                )
            },
        )

        private fun madeCrop(numbers: List<Double>, madeIn: String?): MadeCrop? {
            val (zoom, centerX, centerY) = numbers.takeIf { it.isNotEmpty() } ?: return null
            return MadeCrop(CropState(zoom, centerX, centerY), named<MarginWidth>(madeIn))
        }

        private fun frameMargin(width: String?, colour: String?): FrameMargin? = FrameMargin(
            width = named<MarginWidth>(width) ?: return null,
            colour = named<MarginColour>(colour) ?: return null,
        )

        private inline fun <reified T : Enum<T>> named(name: String?): T? = enumValues<T>().find { it.name == name }
    }
}
