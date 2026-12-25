package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.FakeArtLibrary
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.ArtCategory
import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import com.mena97villalobos.theframer.tv.protocol.contentList
import com.mena97villalobos.theframer.tv.protocol.delete
import com.mena97villalobos.theframer.tv.protocol.setFavourite
import com.mena97villalobos.theframer.tv.protocol.setSlideshow
import com.mena97villalobos.theframer.tv.protocol.slideshowIntervals
import com.mena97villalobos.theframer.tv.protocol.slideshowStatus
import com.mena97villalobos.theframer.tv.protocol.thumbnails
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The library requests against the fake Frame: listing, thumbnails, delete, favourites and the slideshow. */
class ArtLibraryIntegrationTest {
    private val timeouts = FrameTvTimeouts(
        pairingMillis = 3_000,
        openMillis = 3_000,
        requestMillis = 1_500,
        preSocketDelayMillis = 50,
        listMillis = 3_000,
    )
    private lateinit var tv: FakeFrameTv
    private lateinit var endpoint: TvEndpoint

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv().start()
        tv.library.photos += listOf("MY_F0001", "MY_F0002", "MY_F0003")
        tv.library.favourites += "MY_F0002"
        endpoint = TvEndpoint("127.0.0.1", tls = false, wsPort = tv.wsPort, restPort = tv.httpPort)
    }

    @AfterTest
    fun tearDown() {
        tv.close()
    }

    private suspend fun openSession(): ArtSession {
        val client = FrameTvClient(createTvHttpClient(), createD2dSender(), timeouts, receiver = createD2dReceiver())
        return client.openArt(endpoint, client.pair(endpoint, null))
    }

    private fun <T> withSession(block: suspend (ArtSession) -> T): T = runBlocking {
        val art = openSession()
        try {
            block(art)
        } finally {
            art.close()
        }
    }

    @Test
    fun contentListHasEveryFolderAndAFavouriteTwice() = withSession { art ->
        val items = art.contentList()
        assertEquals(
            listOf("MY_F0001", "MY_F0002", "MY_F0003"),
            items.filter { it.categoryId == ArtCategory.MY_PHOTOS }.map { it.contentId },
        )
        assertEquals(listOf("MY_F0002"), items.filter { it.categoryId == ArtCategory.FAVOURITES }.map { it.contentId })
        assertTrue(items.any { it.contentId == FakeArtLibrary.STORE_ART })
        assertEquals(3840, items.first().width)
        assertEquals("2026:12:19 12:00:00", items.first().imageDate)
    }

    @Test
    fun contentListWithHtmlEntitiesIsStillRead() {
        tv.behaviour = tv.behaviour.copy(entityEncodedLists = true)
        val items = withSession { it.contentList() }
        assertEquals(3, items.count { it.categoryId == ArtCategory.MY_PHOTOS })
    }

    @Test
    fun thumbnailsArriveKeyedByContentId() = withSession { art ->
        val thumbs = art.thumbnails(listOf("MY_F0001", "MY_F0003"))
        assertEquals(setOf("MY_F0001", "MY_F0003"), thumbs.keys)
        assertContentEquals(tv.library.thumbnailFor("MY_F0003"), thumbs.getValue("MY_F0003"))
    }

    @Test
    fun thumbnailsOverTlsArriveToo() {
        tv.behaviour = tv.behaviour.copy(securedThumbnails = true)
        val thumbs = withSession { it.thumbnails(listOf("MY_F0002")) }
        assertContentEquals(tv.library.thumbnailFor("MY_F0002"), thumbs.getValue("MY_F0002"))
    }

    @Test
    fun aPictureWithNoThumbnailIsLeftOut() = withSession { art ->
        val thumbs = art.thumbnails(listOf("MY_F0001", "MY_GONE", "MY_F0002"))
        assertEquals(setOf("MY_F0001", "MY_F0002"), thumbs.keys)
    }

    @Test
    fun aLastPictureWithNoThumbnailEndsTheStreamEarly() = withSession { art ->
        val thumbs = art.thumbnails(listOf("MY_F0001", "MY_GONE"))
        assertEquals(setOf("MY_F0001"), thumbs.keys)
    }

    @Test
    fun deleteSendsTheIdsAndTheListShrinks() = withSession { art ->
        art.delete(listOf("MY_F0001", "MY_F0002"))
        assertEquals(listOf(listOf("MY_F0001", "MY_F0002")), tv.library.deleteRequests)
        val left = art.contentList().filter { it.categoryId == ArtCategory.MY_PHOTOS }.map { it.contentId }
        assertEquals(listOf("MY_F0003"), left)
    }

    @Test
    fun deleteOnATvThatDoesNotAnswerStillReturns() {
        tv.behaviour = tv.behaviour.copy(answerDelete = false)
        withSession { it.delete(listOf("MY_F0003")) }
        assertEquals(listOf("MY_F0001", "MY_F0002"), tv.library.photos.toList())
    }

    @Test
    fun favouriteOnAndOff() = withSession { art ->
        art.setFavourite("MY_F0001", favourite = true)
        art.setFavourite("MY_F0002", favourite = false)
        assertEquals(setOf("MY_F0001"), tv.library.favourites.toSet())
        val request = tv.artRequests.last { it["request"]?.jsonPrimitive?.content == "change_favorite" }
        assertEquals("off", request["status"]?.jsonPrimitive?.content)
    }

    @Test
    fun slideshowIsSetAndReadBackOnArtApi6() {
        tv.behaviour = tv.behaviour.copy(apiVersion = "6.0.0.0")
        withSession { art ->
            assertNull(art.slideshowStatus("6.0.0.0")?.minutes)
            assertTrue(art.setSlideshow("6.0.0.0", minutes = 15, categoryId = ArtCategory.FAVOURITES, shuffle = true))
            val status = art.slideshowStatus("6.0.0.0")
            assertEquals(15, status?.minutes)
            assertEquals(ArtCategory.FAVOURITES, status?.categoryId)
            assertEquals(true, status?.shuffle)
        }
        assertEquals(FakeArtLibrary.Slideshow("15", "MY-C0004", "shuffleslideshow"), tv.library.slideshow)
    }

    @Test
    fun slideshowOffSendsOff() = withSession { art ->
        art.setSlideshow("5.0.0.0", minutes = null, categoryId = ArtCategory.MY_PHOTOS, shuffle = false)
        assertEquals(FakeArtLibrary.Slideshow("off", "MY-C0002", "slideshow"), tv.library.slideshow)
    }

    @Test
    fun anOlderTvGetsAutoRotation() {
        tv.behaviour = tv.behaviour.copy(apiVersion = "2.03")
        withSession { art ->
            art.setSlideshow(
                "2.03",
                minutes = 60,
                categoryId = ArtCategory.MY_PHOTOS,
                shuffle = false,
            )
        }
        val names = tv.artRequests.mapNotNull { it["request"]?.jsonPrimitive?.content }
        assertTrue("set_auto_rotation_status" in names)
        assertTrue("set_slideshow_status" !in names)
        assertEquals("60", tv.library.slideshow.value)
    }

    @Test
    fun anUnknownVersionFallsBackFromAnErrorToAutoRotation() {
        tv.behaviour = tv.behaviour.copy(apiVersion = "2.03")
        withSession { art -> art.setSlideshow(null, minutes = 3, categoryId = ArtCategory.MY_PHOTOS, shuffle = true) }
        val names = tv.artRequests.mapNotNull { it["request"]?.jsonPrimitive?.content }
        assertEquals(listOf("set_slideshow_status", "set_auto_rotation_status"), names.filter { it.startsWith("set_") })
        assertEquals("3", tv.library.slideshow.value)
    }

    @Test
    fun intervalsComeFromArtApi6() {
        tv.behaviour = tv.behaviour.copy(apiVersion = "6.0.0.0", entityEncodedLists = true)
        assertEquals(listOf(3, 15, 60, 720, 1440, 10080), withSession { it.slideshowIntervals("6.0.0.0") })
    }

    @Test
    fun twoUploadsInARowKeepTheirOwnIdsWhenTheConfirmationIsLate() {
        // The first upload returns on its send_image reply; its id-less image_added lands in the second's inbox.
        tv.behaviour = tv.behaviour.copy(imageAddedDelayMillis = 20)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 7, 0xFF.toByte(), 0xD9.toByte())
        val ids = withSession { art -> List(2) { art.upload(jpeg, "2026:12:20 12:00:00") {} } }
        assertEquals(tv.uploads.map { it.contentId }, ids)
        assertEquals(listOf("MY_F0049", "MY_F0050"), ids)
    }

    @Test
    fun anUploadConfirmedAfterTheWaitIsFoundAndNotTakenForTheNextOne() {
        // Neither upload is confirmed in time, and each confirmation comes while the app is busy with something else.
        tv.behaviour = tv.behaviour.copy(sendImageReply = false, imageAddedDelayMillis = 500)
        val hurried = timeouts.copy(imageAddedMillis = 200)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 7, 0xFF.toByte(), 0xD9.toByte())
        val ids = runBlocking {
            val client = FrameTvClient(createTvHttpClient(), createD2dSender(), hurried)
            val art = client.openArt(endpoint, client.pair(endpoint, null))
            List(2) { art.upload(jpeg, "2026:12:20 12:00:0$it") {} }.also { art.close() }
        }
        assertEquals(listOf("MY_F0049", "MY_F0050"), ids)
        assertEquals(2, tv.uploads.size)
    }

    @Test
    fun aPictureAnnouncedBeforeTheUploadIsNotTakenForIt() {
        tv.behaviour = tv.behaviour.copy(sendImageReply = false, imageAddedDelayMillis = 300)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 7, 0xFF.toByte(), 0xD9.toByte())
        val id = withSession { art ->
            tv.announce("MY_F0777")
            art.upload(jpeg, "2026:12:20 12:00:00") {}
        }
        assertEquals("MY_F0049", id)
    }

    @Test
    fun intervalsAreEmptyBeforeArtApi6() {
        assertEquals(emptyList(), withSession { it.slideshowIntervals("5.0.0.0") })
        val names = tv.artRequests.mapNotNull { it["request"]?.jsonPrimitive?.content }
        assertTrue("get_available_slideshow_intervals" !in names)
    }
}
