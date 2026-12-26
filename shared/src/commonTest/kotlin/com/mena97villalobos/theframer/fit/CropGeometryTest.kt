package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.FramePanel
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CropGeometryTest {
    private val frame = 1080.0

    private fun assertInsideAndSixteenByNine(geometry: CropGeometry, state: CropState) {
        val rect = geometry.cropRect(state)
        assertTrue(rect.left >= 0 && rect.top >= 0, "rect starts inside: $rect")
        assertTrue(rect.right <= geometry.imageWidth, "rect ends inside horizontally: $rect")
        assertTrue(rect.bottom <= geometry.imageHeight, "rect ends inside vertically: $rect")
        assertTrue(rect.width >= 1 && rect.height >= 1, "rect is not empty: $rect")
        assertTrue(abs(rect.width * 9 - rect.height * 16) <= 16, "rect is 16:9 within a pixel: $rect")
        val left = geometry.cropLeft(geometry.clamp(state))
        val top = geometry.cropTop(geometry.clamp(state))
        assertTrue(left >= -1e-9 && top >= -1e-9, "continuous crop starts inside: $left, $top")
        assertTrue(left + geometry.cropWidth(geometry.clamp(state)) <= geometry.imageWidth + 1e-9)
        assertTrue(top + geometry.cropHeight(geometry.clamp(state)) <= geometry.imageHeight + 1e-9)
    }

    @Test
    fun landscapePhotoCoverCropUsesFullWidth() {
        val geometry = CropGeometry(4000, 3000)
        assertEquals(4000.0, geometry.coverWidth)
        assertEquals(2250.0, geometry.coverHeight)
        assertEquals(PixelRect(0, 375, 4000, 2250), geometry.cropRect(geometry.initial()))
    }

    @Test
    fun portraitPhotoCoverCropUsesFullWidthCentred() {
        val geometry = CropGeometry(3000, 4000)
        val rect = geometry.cropRect(geometry.initial())
        assertEquals(PixelRect(0, 1156, 3000, 1688), rect)
        assertInsideAndSixteenByNine(geometry, geometry.initial())
    }

    @Test
    fun panoramaCoverCropUsesFullHeight() {
        val geometry = CropGeometry(12000, 2000)
        val rect = geometry.cropRect(geometry.initial())
        assertEquals(2000, rect.height)
        assertEquals(3556, rect.width)
        assertEquals((12000 - 3556) / 2, rect.left)
        assertEquals(0, rect.top)
    }

    @Test
    fun exactSixteenByNineCoverCropIsTheWholeImage() {
        val geometry = CropGeometry(FramePanel.WIDTH, FramePanel.HEIGHT)
        assertEquals(PixelRect(0, 0, 3840, 2160), geometry.cropRect(geometry.initial()))
    }

    @Test
    fun oddSizesStayInsideAndSixteenByNine() {
        listOf(1 to 1, 7 to 3, 333 to 777, 1001 to 563, 4031 to 3023, 2 to 9000).forEach { (w, h) ->
            val geometry = CropGeometry(w, h)
            assertInsideAndSixteenByNine(geometry, geometry.initial())
        }
    }

    @Test
    fun tinyImageCannotZoom() {
        val geometry = CropGeometry(320, 180)
        assertEquals(1.0, geometry.maxZoom)
        assertFalse(geometry.canZoom)
        val zoomed = geometry.zoomAround(geometry.initial(), 4.0, 100.0, 100.0, frame)
        assertEquals(1.0, zoomed.zoom)
        assertEquals(PixelRect(0, 0, 320, 180), geometry.cropRect(zoomed))
        assertEquals(0f, geometry.zoomShare(zoomed))
        assertEquals(1.0, geometry.withZoomShare(zoomed, 1f).zoom)
    }

    @Test
    fun maxZoomIsEightTimesCoverForLargeImages() {
        val geometry = CropGeometry(8000, 6000)
        assertEquals(CropGeometry.MAX_ZOOM, geometry.maxZoom)
        val zoomed = geometry.zoomAround(geometry.initial(), 1000.0, 540.0, 303.0, frame)
        assertEquals(8.0, zoomed.zoom)
        assertEquals(1000, geometry.cropRect(zoomed).width)
    }

    @Test
    fun maxZoomStopsAtMinimumCropWidthForMediumImages() {
        val geometry = CropGeometry(1920, 1080)
        assertEquals(4.0, geometry.maxZoom)
        val zoomed = geometry.zoomAround(geometry.initial(), 100.0, 540.0, 303.0, frame)
        assertEquals(480, geometry.cropRect(zoomed).width)
    }

    @Test
    fun zoomNeverGoesBelowCover() {
        val geometry = CropGeometry(4000, 3000)
        val out = geometry.zoomAround(geometry.initial(), 0.01, 0.0, 0.0, frame)
        assertEquals(1.0, out.zoom)
        assertEquals(PixelRect(0, 375, 4000, 2250), geometry.cropRect(out))
    }

    @Test
    fun focalPointStaysFixedWhileZooming() {
        val geometry = CropGeometry(8000, 6000)
        val start = geometry.zoomAround(geometry.initial(), 2.0, frame / 2, frame * 9 / 32, frame)
        val focalX = 300.0
        val focalY = 200.0
        val before = sourceUnder(geometry, start, focalX, focalY)
        val after = geometry.zoomAround(start, 1.5, focalX, focalY, frame)
        assertEquals(3.0, after.zoom, 1e-9)
        val moved = sourceUnder(geometry, after, focalX, focalY)
        assertEquals(before.first, moved.first, 1e-6)
        assertEquals(before.second, moved.second, 1e-6)
    }

    @Test
    fun focalPointStaysFixedZoomingOutInTheMiddle() {
        val geometry = CropGeometry(8000, 6000)
        val start = CropState(zoom = 6.0, centerX = 4000.0, centerY = 3000.0)
        val before = sourceUnder(geometry, start, 700.0, 100.0)
        val after = geometry.zoomAround(start, 0.5, 700.0, 100.0, frame)
        val moved = sourceUnder(geometry, after, 700.0, 100.0)
        assertEquals(before.first, moved.first, 1e-6)
        assertEquals(before.second, moved.second, 1e-6)
    }

    @Test
    fun panMovesThePictureWithTheFinger() {
        val geometry = CropGeometry(8000, 6000)
        val start = CropState(zoom = 4.0, centerX = 4000.0, centerY = 3000.0)
        val moved = geometry.pan(start, dx = 108.0, dy = -54.0, openingWidth = frame)
        // 4x zoom: the crop is 2000 px wide, so one frame pixel is 2000 / 1080 source pixels.
        assertEquals(4000.0 - 200.0, moved.centerX, 1e-9)
        assertEquals(3000.0 + 100.0, moved.centerY, 1e-9)
    }

    @Test
    fun panIsClampedAtEveryEdge() {
        val geometry = CropGeometry(4000, 3000)
        val zoomed = CropState(zoom = 2.0, centerX = 2000.0, centerY = 1500.0)
        val farLeft = geometry.pan(zoomed, 1e7, 1e7, frame)
        assertEquals(PixelRect(0, 0, 2000, 1125), geometry.cropRect(farLeft))
        val farRight = geometry.pan(zoomed, -1e7, -1e7, frame)
        assertEquals(PixelRect(2000, 1875, 2000, 1125), geometry.cropRect(farRight))
    }

    @Test
    fun coverCropCannotPanAlongTheFullAxis() {
        val geometry = CropGeometry(4000, 3000)
        val moved = geometry.pan(geometry.initial(), 500.0, 0.0, frame)
        assertEquals(PixelRect(0, 375, 4000, 2250), geometry.cropRect(moved))
        val down = geometry.pan(geometry.initial(), 0.0, -1e6, frame)
        assertEquals(PixelRect(0, 750, 4000, 2250), geometry.cropRect(down))
    }

    @Test
    fun zoomingOutAtAnEdgeClampsBackInside() {
        val geometry = CropGeometry(4000, 3000)
        val corner = geometry.pan(CropState(zoom = 8.0, centerX = 2000.0, centerY = 1500.0), -1e7, -1e7, frame)
        val rectAtCorner = geometry.cropRect(corner)
        assertEquals(4000, rectAtCorner.right)
        assertEquals(3000, rectAtCorner.bottom)
        val out = geometry.zoomAround(corner, 0.25, 0.0, 0.0, frame)
        assertEquals(2.0, out.zoom, 1e-9)
        assertInsideAndSixteenByNine(geometry, out)
        val rect = geometry.cropRect(out)
        assertEquals(4000, rect.right)
        assertEquals(3000, rect.bottom)
    }

    @Test
    fun extremeGesturesNeverLeaveTheImage() {
        val sizes = listOf(4000 to 3000, 3000 to 4000, 12000 to 2000, 3840 to 2160, 320 to 180, 500 to 4000)
        val steps = listOf(
            doubleArrayOf(0.0, 0.0, 1e6, -1e6, 50.0),
            doubleArrayOf(1080.0, 607.0, -3e5, 2e5, 0.001),
            doubleArrayOf(-500.0, 9e4, 10.0, 10.0, 7.0),
            doubleArrayOf(540.0, 303.0, 0.0, 0.0, 1e9),
            doubleArrayOf(540.0, 303.0, -1e9, -1e9, 1e-9),
        )
        sizes.forEach { (w, h) ->
            val geometry = CropGeometry(w, h)
            var state = geometry.initial()
            steps.forEach { s ->
                state = geometry.transform(state, s[0], s[1], s[2], s[3], s[4], frame)
                assertTrue(state.zoom in 1.0..geometry.maxZoom, "zoom in range for $w x $h: $state")
                assertInsideAndSixteenByNine(geometry, state)
            }
        }
    }

    @Test
    fun degenerateGestureInputsLeaveTheStateAlone() {
        val geometry = CropGeometry(4000, 3000)
        val start = geometry.initial()
        assertEquals(start, geometry.zoomAround(start, Double.NaN, 1.0, 1.0, frame))
        assertEquals(start, geometry.zoomAround(start, 0.0, 1.0, 1.0, frame))
        assertEquals(start, geometry.pan(start, 10.0, 10.0, 0.0))
    }

    @Test
    fun resetReturnsToCentredCover() {
        val geometry = CropGeometry(4000, 3000)
        assertEquals(CropState(1.0, 2000.0, 1500.0), geometry.initial())
        assertEquals(geometry.initial(), geometry.clamp(geometry.initial()))
    }

    @Test
    fun onlyACropMuchSmallerThanThePanelIsCalledSoft() {
        val geometry = CropGeometry(6000, 4000)
        assertFalse(geometry.isSoft(geometry.initial()))
        // 3000 pixels across, all a Chicago picture has, is enough.
        assertFalse(geometry.isSoft(geometry.initial().copy(zoom = 2.0)))
        assertFalse(geometry.isSoft(geometry.initial().copy(zoom = 6000.0 / 2560)))
        assertTrue(geometry.isSoft(geometry.initial().copy(zoom = 2.4)))
    }

    @Test
    fun theZoomButtonsKeepTheMiddleAndStopAtTheEnds() {
        val geometry = CropGeometry(8000, 6000)
        val start = CropState(zoom = 2.0, centerX = 3000.0, centerY = 2500.0)
        val closer = geometry.zoomBy(start, 1.25)
        assertEquals(CropState(2.5, 3000.0, 2500.0), closer)
        assertEquals(1.0, geometry.zoomBy(start, 0.1).zoom)
        assertEquals(CropGeometry.MAX_ZOOM, geometry.zoomBy(start, 100.0).zoom)
    }

    @Test
    fun theZoomSliderGoesInEvenStepsAndBack() {
        val geometry = CropGeometry(8000, 6000)
        val start = geometry.initial()
        assertEquals(0f, geometry.zoomShare(start))
        assertEquals(2.0, geometry.withZoomShare(start, 1f / 3).zoom, 1e-6)
        assertEquals(4.0, geometry.withZoomShare(start, 2f / 3).zoom, 1e-6)
        assertEquals(CropGeometry.MAX_ZOOM, geometry.withZoomShare(start, 1f).zoom, 1e-6)
        assertEquals(0.4f, geometry.zoomShare(geometry.withZoomShare(start, 0.4f)), 1e-5f)
    }

    @Test
    fun onlyWaysWithMoreOfThePictureAreOffered() {
        val upAndDown = listOf(CropMove.Up, CropMove.Down)
        val leftAndRight = listOf(CropMove.Left, CropMove.Right)
        val photo = CropGeometry(4000, 3000)
        assertEquals(upAndDown, photo.movesAt(photo.initial()))
        assertEquals(CropMove.entries.toList(), photo.movesAt(photo.zoomBy(photo.initial(), 1.25)))
        val panorama = CropGeometry(12000, 2000)
        assertEquals(leftAndRight, panorama.movesAt(panorama.initial()))
        // Of the TV's shape, or within a hair of it: there is nothing to choose.
        val still = CropGeometry(4000, 2270)
        assertEquals(emptyList(), still.movesAt(still.initial()))
        // To the sides there is only the border that was left out.
        val bordered = CropGeometry(4000, 3000, PixelRect(60, 50, 3880, 2900))
        assertEquals(upAndDown, bordered.movesAt(bordered.initial()))
    }

    @Test
    fun theHintToDragShowsUntilSomethingWasChanged() {
        val painting = CropGeometry(8000, 6000)
        assertEquals(CropNote.Movable, painting.noteAt(painting.initial(), isUntouched = true))
        assertEquals(CropNote.None, painting.noteAt(painting.initial(), isUntouched = false))
        // All of a picture of the TV's shape is on the TV already.
        val still = CropGeometry(7680, 4320)
        assertEquals(CropNote.None, still.noteAt(still.initial(), isUntouched = true))
        // That it may look soft matters more.
        val small = CropGeometry(1600, 1200)
        assertEquals(CropNote.Soft, small.noteAt(small.initial(), isUntouched = true))
    }

    @Test
    fun stepsStopAtTheBorderThatWasLeftOut() {
        val geometry = CropGeometry(4000, 3000, PixelRect(60, 50, 3880, 2900))
        fun after(steps: Int, step: CropMove) =
            geometry.cropRect(generateSequence(geometry.initial()) { geometry.move(it, step) }.take(steps + 1).last())
        val start = geometry.cropRect(geometry.initial())
        assertEquals(50, after(20, CropMove.Up).top)
        assertEquals(2950, after(20, CropMove.Down).bottom)
        assertEquals(start, after(3, CropMove.Left))
        assertEquals(start, after(3, CropMove.Right))
    }

    @Test
    fun aStepNeverGoesTheOtherWay() {
        // Dragged into the border on purpose: a step up must not bring the crop down again.
        val geometry = CropGeometry(4000, 3000, PixelRect(60, 50, 3880, 2900))
        val dragged = geometry.pan(geometry.initial(), dx = 0.0, dy = 5000.0, openingWidth = 1000.0)
        assertEquals(0, geometry.cropRect(dragged).top)
        assertEquals(dragged, geometry.move(dragged, CropMove.Up))
        // Zoomed out so far that both borders show, there is no way left or right either.
        val whole = geometry.zoomBy(geometry.initial(), 0.5)
        assertEquals(whole, geometry.move(whole, CropMove.Left))
        assertEquals(whole, geometry.move(whole, CropMove.Right))
    }

    @Test
    fun aMoveGoesOverThePictureAndStopsAtItsEdge() {
        val geometry = CropGeometry(8000, 6000)
        val start = CropState(zoom = 4.0, centerX = 4000.0, centerY = 3000.0)
        assertEquals(3800.0, geometry.move(start, CropMove.Left).centerX, 1e-9)
        assertEquals(3000.0 + 112.5, geometry.move(start, CropMove.Down).centerY, 1e-9)
        val farRight = generateSequence(start) { geometry.move(it, CropMove.Right) }.take(50).last()
        assertEquals(8000, geometry.cropRect(farRight).right)
    }

    @Test
    fun theCropStartsInsideTheBorder() {
        // A 4:3 painting with black strips of 100 pixels at the left, 60 at the right, 80 at the top and none below.
        val content = PixelRect(left = 100, top = 80, width = 3840, height = 2920)
        val geometry = CropGeometry(4000, 3000, content)
        val rect = geometry.cropRect(geometry.initial())
        assertEquals(PixelRect(left = 100, top = 460, width = 3840, height = 2160), rect)
        // The border is still there for whoever zooms out.
        val out = geometry.zoomAround(geometry.initial(), 0.5, 540.0, 303.0, frame)
        assertEquals(4000, geometry.cropRect(out).width)
    }

    @Test
    fun aPictureTooSmallToZoomKeepsItsBorder() {
        val geometry = CropGeometry(400, 300, PixelRect(20, 20, 360, 260))
        assertEquals(1.0, geometry.initial().zoom)
        assertInsideAndSixteenByNine(geometry, geometry.initial())
    }

    @Test
    fun aRectScalesIntoASmallerCopyAndStaysInside() {
        val rect = PixelRect(left = 1000, top = 375, width = 3000, height = 1688)
        assertEquals(PixelRect(512, 192, 1536, 864), rect.scaledTo(2048, 1536, 4000, 3000))
        val whole = PixelRect(0, 0, 4000, 3000)
        assertEquals(PixelRect(0, 0, 2047, 1535), whole.scaledTo(2047, 1535, 4000, 3000))
        val corner = PixelRect(3999, 2999, 1, 1)
        assertEquals(PixelRect(9, 9, 1, 1), corner.scaledTo(10, 10, 4000, 3000))
    }

    private fun sourceUnder(geometry: CropGeometry, state: CropState, x: Double, y: Double): Pair<Double, Double> {
        val perFrame = geometry.cropWidth(state) / frame
        return (geometry.cropLeft(state) + x * perFrame) to (geometry.cropTop(state) + y * perFrame)
    }
}
