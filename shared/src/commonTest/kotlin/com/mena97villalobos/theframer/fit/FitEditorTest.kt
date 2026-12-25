package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A bitmap of [width] by [height] grey pixels. */
private class GreyBitmap(override val width: Int, override val height: Int) : ImageBitmap {
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha: Boolean = false
    override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888

    override fun readPixels(
        buffer: IntArray,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
        bufferOffset: Int,
        stride: Int,
    ) = buffer.fill(0x777777)

    override fun prepareToDraw() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class FitEditorTest {
    private val photo = ImageSource.Local("content://photos/1")
    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    /** A 4000 x 3000 photo behind a small preview. */
    private fun opened(source: ImageSource, orientation: ExifOrientation = ExifOrientation.Normal) = LoadedImage(
        preview = GreyBitmap(orientation.orientedWidth(400, 300), orientation.orientedHeight(400, 300)),
        original = OriginalImage(source, rawWidth = 4000, rawHeight = 3000, orientation = orientation),
    )

    private fun editor(turns: Int = 0, crop: CropState? = null, load: PictureLoader = { source, _ -> opened(source) }) =
        FitEditor(photo, turns, crop, load, turn = { opened(photo, it.original.orientation.turnedRight()) })

    private val FitEditor.image: LoadedImage get() = assertIs<Opening.Done>(opening).image

    @Test
    fun openingTellsHowMuchHasArrived() = runTest {
        val arrived = CompletableDeferred<Unit>()
        val editor = editor { source, onProgress ->
            onProgress(0.4f)
            arrived.await()
            opened(source)
        }
        assertEquals(Opening.Running(share = null), editor.opening)
        val job = launch { editor.open() }
        runCurrent()
        assertEquals(Opening.Running(share = 0.4f), editor.opening)
        arrived.complete(Unit)
        job.join()
        assertEquals(4000, editor.image.original.width)
    }

    @Test
    fun aFailureSaysWhyAndTheNextTryOpensThePicture() = runTest {
        var tries = 0
        val editor = editor { source, _ ->
            tries++
            if (tries == 1) throw PictureProblem("The download was cut off. Try again.")
            opened(source)
        }
        editor.open()
        assertEquals(Opening.Failed("The download was cut off. Try again."), editor.opening)
        editor.open()
        assertEquals(3000, editor.image.original.height)
    }

    @Test
    fun aRawErrorNeverReachesTheUser() = runTest {
        val editor = editor { _, _ -> error("/data/user/0/cache/x: open failed: ENOENT") }
        editor.open()
        assertEquals(Opening.Failed("This file is not a picture the phone can open."), editor.opening)
    }

    @Test
    fun turningStartsTheCropAgainAndEveryTapCounts() = runTest {
        val editor = editor(crop = CropState(2.0, 1000.0, 900.0))
        editor.open()
        // Two quick taps: the second waits for the first.
        launch { editor.turnRight() }
        launch { editor.turnRight() }
        runCurrent()
        assertEquals(2, editor.turns)
        assertEquals(ExifOrientation.Rotate180, editor.image.original.orientation)
        assertNull(editor.crop)
        repeat(2) { editor.turnRight() }
        assertEquals(0, editor.turns)
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
    }

    @Test
    fun resettingUndoesTheTurnsAndTheCrop() = runTest {
        val editor = editor(turns = 1, crop = CropState(2.0, 1000.0, 900.0))
        editor.open()
        assertFalse(editor.isUntouched)
        editor.reset()
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
        assertEquals(0, editor.turns)
        assertNull(editor.crop)
        assertTrue(editor.isUntouched)
        // A turn alone is something to undo, and so is a crop alone.
        editor.turnRight()
        assertFalse(editor.isUntouched)
        editor.reset()
        editor.crop = CropState(2.0, 1000.0, 900.0)
        assertFalse(editor.isUntouched)
        editor.reset()
        assertTrue(editor.isUntouched)
    }

    @Test
    fun aTurnThatFailsSaysWhyAndTheNextTryBringsThePictureBack() = runTest {
        val tooLarge = "This picture is too large for the phone to open."
        val editor = FitEditor(photo, load = { source, _ -> opened(source) }, turn = { throw PictureProblem(tooLarge) })
        editor.open()
        editor.turnRight()
        assertEquals(Opening.Failed(tooLarge), editor.opening)
        assertEquals(0, editor.turns)
        editor.open()
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
    }

    @Test
    fun aTurnedAndMovedPictureComesBackAsItWas() = runTest {
        val crop = CropState(zoom = 2.5, centerX = 1234.5, centerY = 678.25)
        val saver = FitEditor.saver(photo)
        val saved = with(saver) { scope.save(FitEditor(photo, turns = 3, crop = crop)) }
        val restored = checkNotNull(saver.restore(checkNotNull(saved)))
        assertEquals(3, restored.turns)
        assertEquals(crop, restored.crop)
        val untouched = with(saver) { scope.save(FitEditor(photo)) }
        assertNull(checkNotNull(saver.restore(checkNotNull(untouched))).crop)

        val reopened = editor(turns = 3, crop = crop)
        reopened.open()
        assertEquals(ExifOrientation.Rotate270, reopened.image.original.orientation)
        assertEquals(crop, reopened.crop)
    }
}
