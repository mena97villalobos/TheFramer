package com.mena97villalobos.theframer.fit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MEDIUM = 320

class MarginGeometryTest {
    private fun CropGeometry.at(zoom: Double) = clamp(initial().copy(zoom = zoom))

    @Test
    fun aPictureStartsWholeInTheMiddleOfItsMargin() {
        val photo = CropGeometry(4000, 3000, margin = MEDIUM)
        assertEquals(PixelRect(320, 320, 3200, 1520), photo.opening)
        assertEquals(PixelRect(0, 0, 4000, 3000), photo.cropRect(photo.initial()))
        // 1520 high as the opening is, 4:3, and as much of the margin on its left as on its right.
        assertEquals(PixelRect(907, 320, 2026, 1520), photo.place(photo.initial()))
        val portrait = CropGeometry(3000, 4000, margin = MEDIUM)
        assertEquals(PixelRect(0, 0, 3000, 4000), portrait.cropRect(portrait.initial()))
        assertEquals(1520, portrait.place(portrait.initial()).height)
        val panorama = CropGeometry(12000, 2000, margin = MEDIUM)
        val place = panorama.place(panorama.initial())
        assertEquals(3200, place.width)
        assertEquals(534, place.height)
        assertEquals(place.top, 2160 - place.bottom)
    }

    @Test
    fun zoomedToFillTheMarginIsEvenAllAround() {
        val photo = CropGeometry(4000, 3000, margin = MEDIUM)
        val even = photo.justFilling(photo.initial())
        assertEquals(photo.opening, photo.place(even))
        assertEquals(PixelRect(0, 550, 4000, 1900), photo.cropRect(even))
        assertTrue(photo.fillsOpening(even))
        assertFalse(photo.fillsOpening(photo.initial()))
        assertTrue(photo.showsWhole(photo.initial()))
        assertFalse(photo.showsWhole(even))
        // Closer up it is still even, and in between it is neither.
        assertTrue(photo.fillsOpening(photo.zoomBy(even, 1.25)))
        val between = photo.at((photo.wholeZoom + photo.fillZoom) / 2)
        assertFalse(photo.fillsOpening(between) || photo.showsWhole(between))
    }

    @Test
    fun aPictureOfTheShapeOfTheOpeningIsWholeAndEvenAtOnce() {
        val picture = CropGeometry(3200, 1520, margin = MEDIUM)
        assertEquals(picture.opening, picture.place(picture.initial()))
        assertTrue(picture.showsWhole(picture.justFilling(picture.initial())))
        assertTrue(picture.canZoom)
    }

    @Test
    fun aSmallPictureCanAlwaysFillTheOpening() {
        val small = CropGeometry(440, 355, margin = MEDIUM)
        assertEquals(small.opening, small.place(small.justFilling(small.initial())))
        assertTrue(small.canZoom)
        // Without a margin there is nothing to zoom.
        assertFalse(CropGeometry(440, 355).canZoom)
    }

    @Test
    fun theBorderStaysOutUntilOneZoomsOutPastTheWholePicture() {
        val content = PixelRect(left = 100, top = 80, width = 3840, height = 2820)
        val painting = CropGeometry(4000, 3000, content, margin = MEDIUM)
        assertEquals(content, painting.cropRect(painting.initial()))
        val wide = painting.cropRect(painting.justFilling(painting.initial()))
        assertEquals(content.left to content.right, wide.left to wide.right)
        val furthest = painting.at(0.0)
        assertEquals(PixelRect(0, 0, 4000, 3000), painting.cropRect(furthest))
        val onTheWay = painting.cropRect(painting.at((painting.minZoom + painting.wholeZoom) / 2))
        assertTrue(onTheWay.left in 1..99 && onTheWay.top in 1..79, "some of the border: $onTheWay")
    }

    @Test
    fun aBorderAtTheSidesAloneComesBackToo() {
        // The height decides how large it can be, so there is room for this border without making the picture smaller.
        val content = PixelRect(left = 88, top = 0, width = 3912, height = 3000)
        val painting = CropGeometry(4000, 3000, content, margin = MEDIUM)
        assertEquals(content, painting.cropRect(painting.initial()))
        assertEquals(PixelRect(0, 0, 4000, 3000), painting.cropRect(painting.at(0.0)))
        assertTrue(painting.minZoom < painting.wholeZoom)
    }

    @Test
    fun aStepStopsAtEvenMarginsAndAtTheWholePicture() {
        val photo = CropGeometry(4000, 3000, margin = MEDIUM)
        fun steps(from: CropState, factor: Double) = generateSequence(from) { photo.zoomBy(it, factor) }.map { it.zoom }
        assertTrue(photo.fillZoom in steps(photo.initial(), 1.25).take(4), "in reaches even margins")
        val back = steps(photo.at(photo.fillZoom * 1.1), 0.8).take(5).toList()
        assertTrue(photo.fillZoom in back, "out reaches even margins")
        assertTrue(photo.wholeZoom in back, "out reaches the whole picture")
        // From a stop the next step goes on.
        assertTrue(photo.zoomBy(photo.at(photo.fillZoom), 1.25).zoom > photo.fillZoom)
        // Without a margin nothing holds a step up.
        val plain = CropGeometry(8000, 6000)
        assertEquals(2.5, plain.zoomBy(CropState(2.0, 4000.0, 3000.0), 1.25).zoom)
        assertEquals(7.5, plain.zoomBy(CropState(6.0, 4000.0, 3000.0), 1.25).zoom, "8 is the most")
    }

    @Test
    fun aStepStopsAtTheNearerOfTwoStops() {
        // One step is more than all the way from a whole 16:9 picture to even margins.
        val still = CropGeometry(3840, 2160, margin = MEDIUM)
        assertEquals(still.fillZoom, still.zoomBy(still.at(still.fillZoom * 1.05), 1 / ZOOM_STEP).zoom)
        val bordered = CropGeometry(3840, 2160, PixelRect(60, 40, 3720, 2080), margin = MEDIUM)
        assertEquals(bordered.wholeZoom, bordered.zoomBy(bordered.at(0.0), ZOOM_STEP).zoom)
        // A hair away from a stop is at it already.
        assertTrue(still.zoomBy(still.at(still.fillZoom * 0.9999), ZOOM_STEP).zoom > still.fillZoom * 1.1)
        // Without a margin nothing holds a step up, not even a border that was left out.
        val painting = CropGeometry(4000, 3000, PixelRect(60, 50, 3880, 2900))
        assertEquals(1.0, painting.zoomBy(painting.at(1.2), 1 / ZOOM_STEP).zoom)
    }

    @Test
    fun aPhotoIsTwoTapsFromWholeToEvenAndNoneOfThemIsWasted() {
        // Three steps of 1.25 would leave a last one of 1 percent.
        val photo = CropGeometry(4032, 3024, margin = MEDIUM)
        val once = photo.zoomBy(photo.initial(), ZOOM_STEP)
        val twice = photo.zoomBy(once, ZOOM_STEP)
        assertEquals(photo.wholeZoom * ZOOM_STEP, once.zoom, 1e-12)
        assertEquals(photo.fillZoom, twice.zoom)
        assertEquals(photo.wholeZoom, photo.zoomBy(photo.zoomBy(twice, 1 / ZOOM_STEP), 1 / ZOOM_STEP).zoom)
    }

    @Test
    fun everyTapOnAZoomButtonCanBeSeenUntilTheEndIsReached() {
        val random = Random(5)
        repeat(2_000) {
            val picture = random.geometry(margin = MarginWidth.entries.random(random).pixels)
            val name = "${picture.imageWidth} x ${picture.imageHeight}, ${picture.content}, margin ${picture.margin}"
            val stops = listOf(picture.minZoom, picture.wholeZoom, picture.fillZoom, picture.maxZoom)
            listOf(ZOOM_STEP to picture.maxZoom, 1 / ZOOM_STEP to picture.minZoom).forEach { (factor, end) ->
                var state = picture.at(if (factor > 1) picture.minZoom else picture.maxZoom)
                var taps = 0
                while (!picture.zoomBy(state, factor).isAt(state)) {
                    val next = picture.zoomBy(state, factor)
                    val change = maxOf(next.zoom / state.zoom, state.zoom / next.zoom)
                    assertTrue(change <= 1.4, "$name: a jump by $change")
                    // Two stops can be close to each other, and a tap from one to the other says so.
                    if (state.zoom !in stops || next.zoom !in stops) assertTrue(change > 1.1, "$name: only $change")
                    state = next
                    // From whole to even is a long way in a picture 4 pixels wide and 16,000 high.
                    assertTrue(++taps < 100, "$name: no end")
                }
                // Not beside it: the button would stay on and do nothing.
                assertEquals(end, state.zoom, name)
            }
        }
    }

    @Test
    fun anArrowKeyGetsAwayFromEveryStop() {
        val sizes = listOf(4000 to 3000, 1600 to 1200, 1200 to 1600, 1920 to 1080, 2560 to 1440, 440 to 355)
        sizes.forEach { (width, height) ->
            MarginWidth.entries.forEach { margin ->
                val picture = CropGeometry(width, height, margin = margin.pixels)
                listOf(picture.wholeZoom, picture.fillZoom).map { picture.at(it) }.forEach { state ->
                    val share = picture.zoomShare(state)
                    // What the slider does with an arrow key: a hundredth of its length.
                    listOf(share + 0.01f, share - 0.01f).filter { it in 0f..1f }.forEach { asked ->
                        val moved = picture.zoomShare(picture.withZoomShare(state, asked))
                        assertTrue(abs(moved - share) > 0.005f, "$width x $height, $margin: $share to $moved")
                    }
                }
            }
        }
    }

    @Test
    fun theSliderHoldsAtEvenMarginsAndReachesBothEnds() {
        val photo = CropGeometry(4000, 3000, margin = MEDIUM)
        val even = photo.zoomShare(photo.at(photo.fillZoom))
        assertEquals(photo.fillZoom, photo.withZoomShare(photo.initial(), even + 0.005f).zoom)
        assertEquals(photo.fillZoom, photo.withZoomShare(photo.initial(), even - 0.005f).zoom)
        assertTrue(photo.withZoomShare(photo.initial(), even + 0.05f).zoom > photo.fillZoom)
        assertEquals(0f, photo.zoomShare(photo.withZoomShare(photo.initial(), 0f)))
        assertEquals(1f, photo.zoomShare(photo.withZoomShare(photo.initial(), 1f)))
    }

    @Test
    fun softIsAMatterOfTheSizeOnThePanel() {
        // 1100 rows on 1520 are fine, and so are 2200 columns on 3200; stretched over the whole panel they are not.
        val small = CropGeometry(2200, 1100, margin = MEDIUM)
        assertFalse(small.isSoft(small.initial()))
        assertFalse(small.isSoft(small.justFilling(small.initial())))
        val plain = CropGeometry(2200, 1100)
        assertTrue(plain.isSoft(plain.initial()))
        assertTrue(small.isSoft(small.zoomBy(small.justFilling(small.initial()), 1.25)))
    }

    @Test
    fun aWholePictureOfAnyShapeIsNeitherSoftNorEven() {
        listOf(1500 to 2000, 4000 to 3000, 12000 to 2000).forEach { (width, height) ->
            val picture = CropGeometry(width, height, margin = MEDIUM)
            assertFalse(picture.isSoft(picture.initial()), "$width x $height")
            assertFalse(picture.fillsOpening(picture.initial()), "$width x $height")
            assertEquals("Whole picture", picture.zoomLabel(picture.initial()))
            assertEquals("Even margins", picture.zoomLabel(picture.justFilling(picture.initial())))
        }
    }

    @Test
    fun thePictureFollowsTheFingersInEveryMargin() {
        val frame = Rect(left = 20f, top = 40f, right = 1100f, bottom = 647.5f)
        (listOf(0) + MarginWidth.entries.map { it.pixels }).forEach { margin ->
            val photo = CropGeometry(4000, 3000, margin = margin)
            val edge = frame.width * margin / WholePanel.width

            // What of the picture lies under a point of the stage.
            fun under(state: CropState, x: Float, y: Float): Pair<Double, Double> {
                val perPixel = photo.cropWidth(state) / (frame.width - 2 * edge)
                val across = photo.cropLeft(state) + (x - frame.left - edge) * perPixel
                return across to photo.cropTop(state) + (y - frame.top - edge) * perPixel
            }
            val before = CropState(zoom = 2.0, centerX = 2000.0, centerY = 1500.0)
            val after = photo.followed(before, frame, Offset(500f, 300f), pan = Offset(60f, -30f), zoom = 1.2f)
            val (x, y) = under(before, 500f, 300f)
            val (movedX, movedY) = under(after, 560f, 270f)
            assertEquals(x, movedX, 0.01, "margin $margin, across")
            assertEquals(y, movedY, 0.01, "margin $margin, down")
        }
    }

    @Test
    fun aPinchStartsFromWhatShowsAndKeepsThePointBetweenTheFingers() {
        val photo = CropGeometry(4000, 3000, margin = MEDIUM)
        val whole = photo.initial()
        // Not a jump to where it fills the opening.
        assertEquals(whole.zoom * 1.01, photo.transform(whole, 500.0, 240.0, 0.0, 0.0, 1.01, 1000.0).zoom, 1e-9)
        val even = photo.justFilling(whole)
        val closer = photo.zoomAround(even, 1.5, 300.0, 200.0, 1000.0)
        fun under(state: CropState) = photo.cropLeft(state) + 0.3 * photo.cropWidth(state)
        assertEquals(under(even), under(closer), 1e-6)
    }

    @Test
    fun arrowsAreOnlyForWaysThereIsMoreOfThePicture() {
        val photo = CropGeometry(4000, 3000, margin = MEDIUM)
        assertEquals(emptyList(), photo.movesAt(photo.initial()))
        assertEquals(listOf(CropMove.Up, CropMove.Down), photo.movesAt(photo.justFilling(photo.initial())))
        val dragged = photo.pan(photo.initial(), dx = 300.0, dy = 300.0, openingWidth = 1000.0)
        assertEquals(photo.initial(), dragged)
    }

    @Test
    fun whateverThePictureAndTheGestureTheMarginHolds() {
        val random = Random(21)
        repeat(20_000) {
            val picture = random.geometry(margin = MarginWidth.entries.random(random).pixels)
            val name = "${picture.imageWidth} x ${picture.imageHeight}, ${picture.content}, margin ${picture.margin}"
            assertEquals(picture.content, picture.cropRect(picture.initial()), "$name starts with all of the picture")
            assertEquals(
                PixelRect(0, 0, picture.imageWidth, picture.imageHeight),
                picture.cropRect(picture.at(0.0)),
                "$name can show all of the image",
            )
            val state = random.crop(picture)
            val crop = picture.cropRect(state)
            val place = picture.place(state)
            val opening = picture.opening
            assertTrue(
                crop.left >= 0 && crop.top >= 0 && crop.width > 0 && crop.height > 0 &&
                    crop.right <= picture.imageWidth && crop.bottom <= picture.imageHeight,
                "$name: $crop lies in the image",
            )
            assertEquals(opening.left - place.left, place.right - opening.right, "$name: even at the sides")
            assertEquals(opening.top - place.top, place.bottom - opening.bottom, "$name: even above and below")
            assertTrue(place.left >= opening.left && place.top >= opening.top, "$name: $place in $opening")
            if (picture.clamp(state).zoom >= picture.fillZoom) assertEquals(opening, place, "$name: filled")
            assertNotStretched(name, crop, place, perSource = opening.width / picture.cropWidth(picture.clamp(state)))
        }
    }

    /** One pixel of rounding in the crop, and one on the panel. */
    private fun assertNotStretched(name: String, crop: PixelRect, place: PixelRect, perSource: Double) {
        if (minOf(place.width, place.height) <= 2 || minOf(crop.width, crop.height) <= 1) return
        assertTrue(abs(place.width - crop.width * perSource) <= perSource + 1, "$name: $crop on $place across")
        assertTrue(abs(place.height - crop.height * perSource) <= perSource + 1, "$name: $crop on $place down")
    }
}

/** A picture of any size and shape, one in two with a border on some of its sides. */
internal fun Random.geometry(margin: Int): CropGeometry {
    fun size() = if (nextInt(5) == 0) nextInt(1, 40) else exp(nextDouble(ln(40.0), ln(40_000.0))).toInt()
    fun border(of: Int) = if (nextInt(3) == 0) minOf((of * nextDouble(0.0, 0.3)).toInt(), (of - 1) / 2) else 0
    val width = size()
    val height = size()
    val left = border(width)
    val top = border(height)
    val content = PixelRect(left, top, width - left - border(width), height - top - border(height))
    return CropGeometry(width, height, content, margin)
}

/** Any crop, also one that has to be brought back into the picture. */
internal fun Random.crop(of: CropGeometry): CropState = CropState(
    zoom = exp(nextDouble(ln(of.minZoom / 2), ln(of.maxZoom * 2))),
    centerX = nextDouble(-1.0, 2.0) * of.imageWidth,
    centerY = nextDouble(-1.0, 2.0) * of.imageHeight,
)
