package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.FakeArtLibrary
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The "On the TV", slideshow and "Send several" controllers, driven through TvController against the fake TV. */
class TvLibraryFlowTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9, 9, 0xFF.toByte(), 0xD9.toByte())
    private lateinit var tv: FakeFrameTv
    private lateinit var scope: CoroutineScope
    private lateinit var platform: TestPlatform
    private lateinit var controller: TvController

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv().start()
        tv.library.photos += listOf("MY_F0001", "MY_F0002")
        tv.library.favourites += "MY_F0002"
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        platform = TestPlatform(jpeg)
        controller = TvController(platform, scope) { host, _ ->
            TvEndpoint(host, tls = false, wsPort = tv.wsPort, restPort = tv.httpPort)
        }
    }

    @AfterTest
    fun tearDown() {
        runBlocking { controller.close() }
        scope.cancel()
        tv.close()
    }

    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T = withTimeout(
        AWAIT_MILLIS,
    ) { first(predicate) }

    private suspend fun connect() {
        controller.connect("127.0.0.1")
        val connection = controller.state.await {
            it.connection is ConnectionState.Connected || it.connection is ConnectionState.Failed
        }.connection
        assertIs<ConnectionState.Connected>(connection, "connect failed: $connection")
    }

    private suspend fun loadedLibrary(): LibraryListing.Loaded {
        val listing = controller.library.state.await {
            (it.listing as? LibraryListing.Loaded)?.thumbnailsDone == true || it.listing is LibraryListing.Failed
        }.listing
        return assertIs<LibraryListing.Loaded>(listing, "listing failed: $listing")
    }

    private suspend fun noticeAfter(action: () -> Unit): TvNotice {
        action()
        return controller.library.state.await { !it.busy && it.notice != null }.notice!!
    }

    @Test
    fun connectingListsMyPhotosNewestFirstWithThumbnails() = runBlocking {
        connect()
        val loaded = loadedLibrary()
        assertEquals(
            listOf(
                TvPicture("MY_F0002", inSlideshow = true, imageDate = "2026:12:19 12:00:00"),
                TvPicture("MY_F0001", inSlideshow = false, imageDate = "2026:12:19 12:00:00"),
            ),
            loaded.pictures,
        )
        assertContentEquals(tv.library.thumbnailFor("MY_F0001"), loaded.thumbnails.getValue("MY_F0001"))
        assertEquals(2, loaded.thumbnails.size)
    }

    @Test
    fun showSelectsThePicture() = runBlocking {
        connect()
        loadedLibrary()
        val notice = noticeAfter { controller.library.show("MY_F0001") }
        assertEquals(NoticeTone.Unsure, notice.tone)
        assertEquals(listOf("MY_F0001"), tv.selected)
    }

    @Test
    fun theSlideshowMarkFollowsTheTv() = runBlocking {
        connect()
        loadedLibrary()
        val added = noticeAfter { controller.library.setInSlideshow("MY_F0001", inSlideshow = true) }
        assertEquals(NoticeTone.Done, added.tone)
        val loaded = assertIs<LibraryListing.Loaded>(controller.library.state.value.listing)
        assertTrue(loaded.pictures.all { it.inSlideshow })
        assertEquals(setOf("MY_F0001", "MY_F0002"), tv.library.favourites.toSet())
    }

    @Test
    fun deleteSelectedRemovesThemAndSaysSo() = runBlocking {
        connect()
        loadedLibrary()
        controller.library.toggleSelected("MY_F0001")
        controller.library.toggleSelected("MY_F0002")
        val notice = noticeAfter { controller.library.delete(controller.library.state.value.selected.toList()) }
        assertEquals(TvNotice("Deleted 2 pictures.", NoticeTone.Done), notice)
        val state = controller.library.state.value
        assertEquals(emptyList(), assertIs<LibraryListing.Loaded>(state.listing).pictures)
        assertEquals(emptySet(), state.selected)
        assertEquals(listOf(listOf("MY_F0001", "MY_F0002")), tv.library.deleteRequests)
    }

    @Test
    fun slideshowLoadsTheTvsSettingAndApplies() = runBlocking {
        tv.behaviour = tv.behaviour.copy(apiVersion = "6.0.0.0")
        tv.library.slideshow = FakeArtLibrary.Slideshow("1440", "MY-C0004", "shuffleslideshow")
        connect()
        val loaded = controller.slideshow.state.await { !it.loading && it.reported != null }
        assertEquals(SlideshowReport(SlideshowSource.Picked, 1440, shuffle = true), loaded.reported)
        assertEquals(SlideshowSource.Picked, loaded.source)
        assertEquals(1440, loaded.minutes)

        controller.slideshow.chooseSource(SlideshowSource.AllPhotos)
        controller.slideshow.chooseMinutes(15)
        controller.slideshow.setShuffle(false)
        controller.slideshow.apply()
        val applied = controller.slideshow.state.await { !it.applying && it.notice != null }
        assertEquals(NoticeTone.Done, applied.notice?.tone)
        assertEquals(FakeArtLibrary.Slideshow("15", "MY-C0002", "slideshow"), tv.library.slideshow)

        controller.slideshow.chooseSource(SlideshowSource.Off)
        controller.slideshow.apply()
        val off = controller.slideshow.state.await { !it.applying && it.notice?.message == "The slideshow is off." }
        assertEquals(SlideshowSource.Off, off.reported?.source)
        assertEquals("off", tv.library.slideshow.value)
    }

    @Test
    fun sendSeveralUploadsOldestFirstAndAddsToTheSlideshow() = runBlocking {
        platform.exports = listOf(
            KeptExport("/new.jpg", 6, savedAtMillis = 2_000),
            KeptExport("/old.jpg", 6, savedAtMillis = 1_000),
        )
        connect()
        controller.batch.state.await { it.exports.size == 2 }
        controller.batch.toggle("/new.jpg")
        controller.batch.toggle("/old.jpg")
        controller.batch.sendSelected()
        val done = controller.batch.state.await { it.progress == null && it.notice != null }
        assertEquals(TvNotice("Sent 2 pictures.", NoticeTone.Done), done.notice)
        assertEquals(emptySet(), done.selected)
        assertEquals(2, tv.uploads.size)
        val favourites = tv.artRequests.filter { it["request"]?.jsonPrimitive?.content == "change_favorite" }
            .map { it["content_id"]?.jsonPrimitive?.content }
        assertEquals(tv.uploads.map { it.contentId }, favourites)
        // The library lists them again once the batch is done.
        val listed = controller.library.state.await {
            (it.listing as? LibraryListing.Loaded)?.pictures?.size == 4
        }.listing
        assertTrue(assertIs<LibraryListing.Loaded>(listed).pictures.take(2).all { it.inSlideshow })
    }

    @Test
    fun sendSeveralSaysWhenTheTvKeptOneOutOfTheSlideshow() = runBlocking {
        tv.behaviour = tv.behaviour.copy(applyFavourites = false)
        platform.exports = listOf(KeptExport("/one.jpg", 6, savedAtMillis = 1_000))
        connect()
        controller.batch.state.await { it.exports.size == 1 }
        controller.batch.toggle("/one.jpg")
        controller.batch.sendSelected()
        val done = controller.batch.state.await { it.progress == null && it.notice != null }
        assertEquals(
            TvNotice("Sent 1 picture. 1 did not go into the picked slideshow.", NoticeTone.Unsure),
            done.notice,
        )
    }

    @Test
    fun forgettingTheTvClearsTheSections() = runBlocking {
        connect()
        loadedLibrary()
        controller.forget()
        controller.library.state.await { it.listing == LibraryListing.Idle }
        controller.slideshow.state.await { it.reported == null && !it.loading }
        Unit
    }
}
