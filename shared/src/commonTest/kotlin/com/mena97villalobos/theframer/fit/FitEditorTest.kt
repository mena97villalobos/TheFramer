package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.saveable.SaverScope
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
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FitEditorTest {
    private val photo = ImageSource.Local("content://photos/1")
    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun editor(
        turns: Int = 0,
        crop: MadeCrop? = null,
        margin: FrameMargin? = null,
        load: PictureLoader = { source, _ -> openedPhoto(source = source) },
    ) = FitEditor(
        source = photo,
        turns = turns,
        crop = crop,
        margin = margin,
        load = load,
        turn = { openedPhoto(it.original.orientation.turnedRight()) },
    )

    private val closeUp = CropState(zoom = 2.0, centerX = 1000.0, centerY = 900.0)
    private val navy = FrameMargin(MarginWidth.Medium, MarginColour.Navy)

    private val FitEditor.image: LoadedImage get() = assertIs<Opening.Done>(opening).image

    @Test
    fun openingTellsHowMuchHasArrived() = runTest {
        val arrived = CompletableDeferred<Unit>()
        val editor = editor { source, onProgress ->
            onProgress(0.4f)
            arrived.await()
            openedPhoto(source = source)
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
            openedPhoto(source = source)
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
        val editor = editor(crop = MadeCrop(closeUp), margin = navy)
        editor.open()
        // Two quick taps: the second waits for the first.
        launch { editor.turnRight() }
        launch { editor.turnRight() }
        runCurrent()
        assertEquals(2, editor.turns)
        assertEquals(ExifOrientation.Rotate180, editor.image.original.orientation)
        assertNull(editor.crop)
        assertEquals(navy, editor.margin)
        repeat(2) { editor.turnRight() }
        assertEquals(0, editor.turns)
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
    }

    @Test
    fun resettingUndoesTheTurnsTheCropAndTheMargin() = runTest {
        val editor = editor(turns = 1, crop = MadeCrop(closeUp), margin = navy)
        editor.open()
        assertFalse(editor.isUntouched)
        editor.reset()
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
        assertEquals(0, editor.turns)
        assertNull(editor.crop)
        assertNull(editor.margin)
        assertTrue(editor.isUntouched)
        // A turn alone is something to undo, and so is a crop alone, or a margin.
        editor.turnRight()
        assertFalse(editor.isUntouched)
        editor.reset()
        editor.moveCrop(editor.image, closeUp)
        assertFalse(editor.isUntouched)
        editor.reset()
        editor.margin = navy
        assertFalse(editor.isUntouched)
        editor.reset()
        assertTrue(editor.isUntouched)
    }

    @Test
    fun aDragThatLeadsNowhereLeavesThePictureUntouched() = runTest {
        val editor = editor()
        editor.open()
        val geometry = editor.geometryOf(editor.image)
        fun dragged(dx: Double, dy: Double) =
            geometry.transform(geometry.initial(), 333.0, 77.0, panX = dx, panY = dy, factor = 1.0, 1000.0)
        // There is nothing more of it at the sides.
        editor.moveCrop(editor.image, dragged(dx = 50.0, dy = 0.0))
        assertTrue(editor.isUntouched)
        editor.moveCrop(editor.image, dragged(dx = 0.0, dy = 0.01))
        assertFalse(editor.isUntouched)
    }

    @Test
    fun aMarginShowsAllOfAPictureNobodyCropped() = runTest {
        val editor = editor()
        editor.open()
        editor.margin = navy
        val geometry = editor.geometryOf(editor.image)
        assertEquals(MarginWidth.Medium.pixels, geometry.margin)
        assertEquals(PixelRect(0, 0, 4000, 3000), geometry.cropRect(editor.cropOf(editor.image)))
    }

    @Test
    fun tryingOtherMarginsNeverCostsTheCrop() = runTest {
        val editor = editor(margin = navy)
        editor.open()
        val halfway = CropState(zoom = 0.8, centerX = 2000.0, centerY = 1200.0)
        editor.moveCrop(editor.image, halfway)
        val made = editor.cropOf(editor.image)
        listOf(null, navy.copy(width = MarginWidth.Wide), navy.copy(width = MarginWidth.Thin)).forEach {
            editor.margin = it
            editor.cropOf(editor.image)
        }
        editor.margin = navy
        assertEquals(made, editor.cropOf(editor.image))
        // A move in the other margin counts from there on.
        editor.margin = null
        editor.moveCrop(editor.image, closeUp)
        assertEquals(MadeCrop(closeUp), editor.crop)
    }

    @Test
    fun oneWidthIsAlwaysTheSameGeometry() = runTest {
        // A gesture holds on to it, and a new one would end the drag that is under way.
        val editor = editor(margin = navy)
        editor.open()
        val before = editor.geometryOf(editor.image)
        editor.margin = FrameMargin(navy.width, MarginColour.Sage)
        assertSame(before, editor.geometryOf(editor.image))
        editor.margin = null
        assertSame(editor.image.geometry, editor.geometryOf(editor.image))
    }

    @Test
    fun aTurnThatFailsSaysWhyAndTheNextTryBringsThePictureBack() = runTest {
        val tooLarge = "This picture is too large for the phone to open."
        val editor = FitEditor(photo, load = { _, _ -> openedPhoto() }, turn = { throw PictureProblem(tooLarge) })
        editor.open()
        editor.turnRight()
        assertEquals(Opening.Failed(tooLarge), editor.opening)
        assertEquals(0, editor.turns)
        editor.open()
        assertEquals(ExifOrientation.Normal, editor.image.original.orientation)
    }

    /** What the note of an export would say of the picture as it is in [editor]. */
    private fun partIn(editor: FitEditor): ExportedPart = ExportedPart(editor.pictureCrop(editor.image))

    /** The same after somebody opened the photo and did [adjust] to it. */
    private suspend fun keptAfter(adjust: suspend FitEditor.() -> Unit): ExportedPart {
        val editor = editor()
        editor.open()
        editor.adjust()
        return partIn(editor)
    }

    @Test
    fun aKeptPictureOpensTurnedFramedAndCroppedAsItWas() = runTest {
        val kept = keptAfter {
            turnRight()
            margin = navy
            moveCrop(image, geometryOf(image).zoomBy(geometryOf(image).justFilling(cropOf(image)), 1.3))
        }
        val editor = editor()
        editor.open(kept)
        assertEquals(1, editor.turns)
        assertEquals(navy, editor.margin)
        assertEquals(kept, partIn(editor))
    }

    @Test
    fun aKeptPictureNobodyCroppedIsStillUncropped() = runTest {
        val whole = editor()
        whole.open(keptAfter { margin = navy })
        assertNull(whole.crop)
        assertEquals(navy, whole.margin)
        val plain = editor()
        plain.open(keptAfter { })
        assertTrue(plain.isUntouched)
    }

    @Test
    fun whatIsDoneToAKeptPictureIsNotUndoneByOpeningItAgain() = runTest {
        val kept = keptAfter { margin = navy }
        val editor = editor()
        editor.open(kept)
        editor.reset()
        // The phone was turned, or the app was away: the editor is made anew and opens the picture once more.
        val again = restored(saved(editor))
        assertTrue(again.isUntouched)
        assertEquals(true, (saved(editor) as List<*>)[1])
        editor.open(kept)
        assertTrue(editor.isUntouched)
    }

    @Test
    fun aPhotoEditedSinceItWasKeptStartsAnew() = runTest {
        val kept = keptAfter { margin = navy }.copy(bytes = 12_345)
        val editor = editor()
        editor.open(kept)
        assertTrue(editor.isUntouched)
    }

    private fun saved(editor: FitEditor): Any = checkNotNull(with(FitEditor.saver(photo)) { scope.save(editor) })

    private fun restored(saved: Any): FitEditor = checkNotNull(FitEditor.saver(photo).restore(saved))

    @Test
    fun aTurnedAndMovedPictureComesBackAsItWas() = runTest {
        val crop = MadeCrop(CropState(zoom = 2.5, centerX = 1234.5, centerY = 678.25))
        val restored = restored(saved(FitEditor(photo, turns = 3, crop = crop)))
        assertEquals(3, restored.turns)
        assertEquals(crop, restored.crop)
        assertNull(restored.margin)
        val untouched = restored(saved(FitEditor(photo)))
        assertTrue(untouched.isUntouched)

        val reopened = editor(turns = 3, crop = crop)
        reopened.open()
        assertEquals(ExifOrientation.Rotate270, reopened.image.original.orientation)
        assertEquals(crop, reopened.crop)
    }

    @Test
    fun aMarginComesBackWithAndWithoutACrop() {
        val framed = restored(saved(FitEditor(photo, margin = navy)))
        assertEquals(navy, framed.margin)
        assertNull(framed.crop)
        // Cropped in one margin and seen in another.
        val made = MadeCrop(CropState(0.8, 2000.0, 1500.0), madeIn = MarginWidth.Wide)
        val both = restored(saved(FitEditor(photo, turns = 1, crop = made, margin = navy)))
        assertEquals(made, both.crop)
        assertEquals(navy, both.margin)
        val taken = restored(saved(FitEditor(photo, crop = made)))
        assertEquals(made, taken.crop)
        assertNull(taken.margin)
    }

    @Test
    fun onlyPlainValuesAreSaved() {
        // Android writes the list when the app goes to the background, and ends the app over anything else in it.
        val made = MadeCrop(closeUp, madeIn = MarginWidth.Thin)
        val saved = saved(FitEditor(photo, turns = 2, crop = made, margin = navy)) as List<*>
        assertTrue(saved.all { it is Int || it is Boolean || it is Double || it is String }, "$saved")
    }

    @Test
    fun whatVersion020SavedStillOpens() {
        assertTrue(restored(listOf(0)).isUntouched)
        val moved = restored(listOf(1, 2.5, 1234.5, 678.25))
        assertEquals(1, moved.turns)
        assertEquals(MadeCrop(CropState(2.5, 1234.5, 678.25)), moved.crop)
        assertNull(moved.margin)
    }

    @Test
    fun aMarginThisVersionDoesNotKnowIsNone() {
        val restored = restored(listOf(0, "Enormous", "Navy", ""))
        assertNull(restored.margin)
        assertTrue(restored.isUntouched)
    }
}
