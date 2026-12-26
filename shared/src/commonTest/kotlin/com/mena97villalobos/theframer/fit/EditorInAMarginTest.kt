package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.toArgb
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.PictureProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the user does to a picture with a margin, and what is shown, sent and kept of it then. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorInAMarginTest {
    private val photo = ImageSource.Local("content://photos/1")
    private val navy = FrameMargin(MarginWidth.Medium, MarginColour.Navy)
    private val sage = FrameMargin(MarginWidth.Thin, MarginColour.Sage)
    private val halfway = CropState(zoom = 0.8, centerX = 2000.0, centerY = 1200.0)
    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun editor(
        turn: suspend (LoadedImage) -> LoadedImage = { openedPhoto(it.original.orientation.turnedRight()) },
        load: PictureLoader = { _, _ -> openedPhoto() },
    ) = FitEditor(source = photo, load = load, turn = turn)

    private val FitEditor.image: LoadedImage get() = assertIs<Opening.Done>(opening).image

    private val FitEditor.sent: PictureCrop get() = pictureCrop(image)

    private fun saved(editor: FitEditor): Any = checkNotNull(with(FitEditor.saver(photo)) { scope.save(editor) })

    private fun restored(saved: Any): FitEditor = checkNotNull(FitEditor.saver(photo).restore(saved))

    @Test
    fun whereTheCropIsPutIsWhereItShowsInEveryMargin() = runTest {
        val editor = editor()
        editor.open()
        val margins = listOf(null) + MarginWidth.entries.map { navy.copy(width = it) }
        margins.forEach { margin ->
            editor.margin = margin
            val geometry = editor.geometryOf(editor.image)
            val closeUp = CropState(zoom = 2.0, centerX = 2000.0, centerY = 1300.0)
            // Between the whole picture and even margins, then close up, then straight to the side.
            listOf(halfway, closeUp, closeUp.copy(centerX = 1500.0)).map(geometry::clamp).forEach { put ->
                editor.moveCrop(editor.image, put)
                assertEquals(put, editor.cropOf(editor.image), "$margin")
            }
            val made = geometry.clamp(halfway)
            editor.moveCrop(editor.image, made)
            margins.forEach { other ->
                editor.margin = other
                val shown = editor.geometryOf(editor.image).refit(made, from = geometry)
                assertEquals(shown, editor.cropOf(editor.image), "$margin, then $other")
            }
        }
    }

    @Test
    fun whatIsSentIsWhatTheEditorShows() = runTest {
        val editor = editor()
        editor.open()
        val plain = editor.sent
        assertTrue(plain.isDefault)
        assertEquals(WholePanel, plain.place)
        assertNull(plain.state)
        editor.margin = navy
        val framed = editor.sent
        assertFalse(framed.isDefault)
        assertEquals(PixelRect(0, 0, 4000, 3000), framed.rect)
        assertEquals(PixelRect(907, 320, 2026, 1520), framed.place)
        assertEquals(navy.colour.color.toArgb(), framed.margin?.argb)
        assertEquals(editor.cropOf(editor.image), framed.state)
    }

    /** [width] by [height] pixels kept in a margin of [margin] after so many [taps] on a zoom button. */
    private suspend fun keptUnchanged(width: Int, height: Int, margin: MarginWidth, taps: Int) {
        val folder = MemoryExports()
        val exports = ExportLibrary(folder, TestScope(), export = folder::write)
        val load: PictureLoader = { _, _ -> openedPhoto(rawWidth = width, rawHeight = height) }
        val first = editor(load = load)
        first.open()
        first.margin = navy.copy(width = margin)
        repeat(taps) {
            first.moveCrop(first.image, first.geometryOf(first.image).zoomBy(first.cropOf(first.image), ZOOM_STEP))
        }
        val file = exports.fileFor(first.sent)
        val again = editor(load = load)
        again.open(file.adjustment?.let(ExportedPart::decode))
        // Another colour, and back: that is a look, not a change.
        again.margin = again.margin?.copy(colour = MarginColour.Sage, argb = MarginColour.Sage.argb)
        again.margin = again.margin?.copy(colour = MarginColour.Navy, argb = MarginColour.Navy.argb)
        assertEquals(file, exports.fileFor(again.sent), "$width x $height, $margin, $taps taps")
    }

    @Test
    fun aKeptPictureSentAgainWithoutAChangeIsTheSameFile() = runTest {
        // The TV knows a picture by its file, and would get a second copy of it.
        val sizes = listOf(3000 to 4000, 4000 to 3000, 3024 to 4032, 6000 to 4000, 1920 to 1080, 12000 to 2000)
        sizes.forEach { (width, height) ->
            MarginWidth.entries.forEach { margin -> repeat(5) { taps -> keptUnchanged(width, height, margin, taps) } }
        }
    }

    @Test
    fun aKeptPictureThatDoesNotOpenAtOnceStillOpensAsItWasKept() = runTest {
        // Stored on its side, as a phone does it.
        val sideways = openedPhoto(ExifOrientation.Rotate90)
        val before = editor { _, _ -> sideways }
        before.open()
        before.margin = navy
        before.moveCrop(before.image, CropState(zoom = 0.6, centerX = 1500.0, centerY = 1700.0))
        val kept = ExportedPart(before.sent)
        var tries = 0
        val editor = editor { _, _ -> if (tries++ == 0) throw PictureProblem("No connection.") else sideways }
        editor.open(kept)
        assertIs<Opening.Failed>(editor.opening)
        // Somebody turns the phone, and the editor is made anew: it still has to open for the first time.
        assertEquals(saved(editor), saved(restored(saved(editor))))
        editor.open(kept)
        assertEquals(0, editor.turns)
        assertEquals(navy, editor.margin)
        assertEquals(kept, ExportedPart(editor.sent))
    }

    @Test
    fun theMarginOfAKeptPictureIsThereWhileThePictureIsOnItsWay() = runTest {
        val before = editor()
        before.open()
        before.margin = navy
        val kept = ExportedPart(before.sent)
        val arrived = CompletableDeferred<LoadedImage>()
        val editor = editor { _, _ -> arrived.await() }
        launch { editor.open(kept) }
        runCurrent()
        assertIs<Opening.Running>(editor.opening)
        assertEquals(navy, editor.margin)
        // By now it is another photo under the same address: nobody gave that one a margin.
        arrived.complete(openedPhoto(rawWidth = 3000, rawHeight = 2000))
        advanceUntilIdle()
        assertTrue(editor.isUntouched)
    }

    @Test
    fun resettingTakesTheMarginInTheSameMomentAsTheTurns() = runTest {
        val turned = CompletableDeferred<Unit>()
        var isFirst = true
        val editor = editor(
            turn = { image ->
                if (!isFirst) turned.await()
                isFirst = false
                openedPhoto(image.original.orientation.turnedRight())
            },
        )
        editor.open()
        editor.turnRight()
        editor.margin = navy
        launch { editor.reset() }
        runCurrent()
        // The three turns back take a moment, in which the picture can still be sent.
        assertEquals(1, editor.turns)
        assertEquals(navy, editor.margin)
        turned.complete(Unit)
        advanceUntilIdle()
        assertTrue(editor.isUntouched)
    }

    @Test
    fun aMarginChosenWhileThePictureIsBeingResetStays() = runTest {
        val turned = CompletableDeferred<Unit>()
        val editor = editor(
            turn = { image ->
                turned.await()
                openedPhoto(image.original.orientation.turnedRight())
            },
        )
        editor.open()
        editor.margin = navy
        launch { editor.turnRight() }
        launch { editor.reset() }
        runCurrent()
        editor.margin = sage
        turned.complete(Unit)
        advanceUntilIdle()
        assertEquals(sage, editor.margin)
        assertEquals(0, editor.turns)
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
    }

    @Test
    fun aResetThatFailsTakesNothing() = runTest {
        var turns = 0
        val editor = editor(
            turn = { image ->
                if (turns++ > 0) throw PictureProblem("This picture is too large for the phone to open.")
                openedPhoto(image.original.orientation.turnedRight())
            },
        )
        editor.open()
        editor.turnRight()
        editor.margin = navy
        editor.reset()
        assertIs<Opening.Failed>(editor.opening)
        assertEquals(1, editor.turns)
        assertEquals(navy, editor.margin)
    }

    @Test
    fun aResetDuringATurnUndoesThatTurn() = runTest {
        val turned = CompletableDeferred<Unit>()
        val editor = editor(
            turn = { image ->
                turned.await()
                openedPhoto(image.original.orientation.turnedRight())
            },
        )
        editor.open()
        launch { editor.turnRight() }
        runCurrent()
        launch { editor.reset() }
        runCurrent()
        turned.complete(Unit)
        advanceUntilIdle()
        assertTrue(editor.isUntouched)
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
    }
}
