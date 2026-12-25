package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.gallery.ArtSource
import com.mena97villalobos.theframer.gallery.Artwork
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CHRISTMAS_2026 = 20_812L

private fun artwork(id: String, dimensions: String = "", width: Int = 0, height: Int = 0) = Artwork(
    source = ArtSource.Nga,
    id = id,
    title = "Work $id",
    artist = "Artist",
    date = "1889",
    medium = "Oil on canvas",
    dimensions = dimensions,
    imageUrl = "https://example.test/$id.jpg",
    thumbnailUrl = "https://example.test/$id-small.jpg",
    objectUrl = "https://example.test/$id",
    width = width,
    height = height,
)

private fun wide(id: Int) = artwork("$id", width = 3840, height = 2160)

class PictureOfTheDayTest {
    private val ten = (1..10).map(::wide)

    @Test
    fun theSameDayAlwaysGivesTheSamePictures() {
        assertEquals(picturesOfTheDay(ten, CHRISTMAS_2026), picturesOfTheDay(ten, CHRISTMAS_2026))
    }

    @Test
    fun everyPictureHasItsDayBeforeOneComesBack() {
        val days = (0L until 10).map { picturesOfTheDay(ten, CHRISTMAS_2026 + it).first() }
        assertEquals(ten.toSet(), days.toSet())
        assertEquals(days.first(), picturesOfTheDay(ten, CHRISTMAS_2026 + 10).first())
    }

    @Test
    fun showAnotherGoesThroughAllOfThemOnce() {
        val today = picturesOfTheDay(ten, CHRISTMAS_2026)
        assertEquals(ten.size, today.size)
        assertEquals(ten.toSet(), today.toSet())
    }

    @Test
    fun showAnotherIsMixedAnewEveryDay() {
        // The day's own picture moves anyway; what is asked here is the order of the others.
        val same = ten.first()
        val orders = (0L until 5).map { day -> picturesOfTheDay(ten, CHRISTMAS_2026 + day).drop(1) - same }
        assertNotEquals(1, orders.map { order -> order.map { it.id } }.toSet().size)
    }

    @Test
    fun onlyTheDaysOwnPictureIsCalledThePictureOfTheDay() {
        val today = picturesOfTheDay(ten, CHRISTMAS_2026)
        val labels = (0..10).map { skips -> shownPicture(today, skips)?.label }
        assertEquals(listOf("Picture of the day") + List(9) { "Another picture" } + "Picture of the day", labels)
        assertEquals("This picture needs an internet connection.", shownPicture(today, skips = 1)?.offlineLine)
        assertNull(shownPicture(emptyList(), skips = 3))
    }

    @Test
    fun picturesThatAreNotWideAreLeftOut() {
        val tall = artwork("tall", width = 3000, height = 4000)
        val unknown = artwork("unknown")
        assertEquals(listOf(wide(1)), picturesOfTheDay(listOf(tall, unknown, wide(1)), CHRISTMAS_2026))
        assertTrue(picturesOfTheDay(listOf(tall, unknown), CHRISTMAS_2026).isEmpty())
        assertTrue(picturesOfTheDay(emptyList(), CHRISTMAS_2026).isEmpty())
    }

    @Test
    fun picturesThatWouldLookSoftOnTheTvAreLeftOut() {
        val small = artwork("small", width = 1920, height = 1080)
        assertEquals(listOf(wide(1)), picturesOfTheDay(listOf(small, wide(1)), CHRISTMAS_2026))
        // A source that does not give the image's size is not known to be small.
        val sizeUnknown = artwork("unknown", dimensions = "50 x 90 cm")
        assertEquals(listOf(sizeUnknown), picturesOfTheDay(listOf(small, sizeUnknown), CHRISTMAS_2026))
    }

    @Test
    fun theShapeComesFromThePixelsElseFromTheWorksOwnSize() {
        assertEquals(1.25f, artwork("a", "81.3 x 101.6 cm (32 x 40 in.)").widthOverHeight()!!, 0.01f)
        assertEquals(1.27f, artwork("b", "28 7/8 × 36 3/4 in. (73.3 × 93.4 cm)").widthOverHeight()!!, 0.01f)
        assertEquals(1.5f, artwork("c", "20 x 30 x 4.5 cm").widthOverHeight()!!, 0.01f)
        assertEquals(2f, artwork("d", "81.3 x 101.6 cm", width = 2000, height = 1000).widthOverHeight()!!, 0.01f)
        assertNull(artwork("e", "Sheet").widthOverHeight())
        assertNull(artwork("f", "0 x 0 cm").widthOverHeight())
    }

    @Test
    fun thePicturesInTheAppLastForWeeks() {
        val today = picturesOfTheDay(paintingsInTheApp, CHRISTMAS_2026)
        assertTrue(today.size >= 28, "only ${today.size} wide and sharp pictures")
    }
}
