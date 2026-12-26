package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.FakeArtLibrary
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.ArtLookSetting
import com.mena97villalobos.theframer.tv.protocol.ArtLookValue
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The pictures on the TV, its slideshow and sending several, driven through TvController against the fake TV. */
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
        start()
    }

    private fun start(timeouts: FrameTvTimeouts = TEST_TIMEOUTS) {
        platform = TestPlatform(jpeg, timeouts = timeouts)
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

    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
        withTimeout(AWAIT_MILLIS) { first(predicate) }

    private suspend fun connect() {
        controller.onPlainConnection(true)
        controller.connect("127.0.0.1")
        val connection = controller.state.await {
            it.connection is ConnectionState.Connected || it.connection is ConnectionState.Failed
        }.connection
        assertIs<ConnectionState.Connected>(connection, "connect failed: $connection")
    }

    /** What the TV screen does when it opens. */
    private suspend fun loadedLibrary(): LibraryListing.Loaded {
        controller.library.refresh()
        val listing = controller.library.state.await {
            it.loaded?.thumbnailsDone == true || it.listing is LibraryListing.Failed
        }.listing
        return assertIs<LibraryListing.Loaded>(listing, "listing failed: $listing")
    }

    private suspend fun noticeAfter(action: () -> Unit): TvNotice {
        action()
        return controller.library.state.await { !it.busy && it.notice != null }.notice!!
    }

    @Test
    fun theScreenListsMyPhotosNewestFirstWithThumbnails() = runBlocking {
        connect()
        val loaded = loadedLibrary()
        assertEquals(
            listOf(
                TvPicture("MY_F0002", inSlideshow = true, sentOn = "19/12/2026"),
                TvPicture("MY_F0001", inSlideshow = false, sentOn = "19/12/2026"),
            ),
            loaded.pictures,
        )
        assertContentEquals(tv.library.thumbnailFor("MY_F0001"), loaded.thumbnails.getValue("MY_F0001"))
        assertEquals(2, loaded.thumbnails.size)
    }

    @Test
    fun anUnreadableListIsNotAnEmptyTv() = runBlocking {
        tv.behaviour = tv.behaviour.copy(contentListText = "[{broken")
        connect()
        controller.library.refresh()
        val state = controller.library.state.await { it.listing is LibraryListing.Failed || it.loaded != null }
        assertIs<LibraryListing.Failed>(state.listing)
        Unit
    }

    @Test
    fun aListThatComesBackUnreadableAfterADeleteIsNotCalledDeleted() = runBlocking {
        connect()
        loadedLibrary()
        tv.behaviour = tv.behaviour.copy(contentListText = "[{broken")
        val notice = noticeAfter { controller.library.delete(setOf("MY_F0001")) }
        assertEquals(NoticeTone.Failed, notice.tone)
        assertEquals(2, controller.library.state.value.loaded?.pictures?.size)

        // An empty answer where another picture has to be is no proof either.
        tv.behaviour = tv.behaviour.copy(contentListText = "")
        assertEquals(NoticeTone.Unsure, noticeAfter { controller.library.delete(setOf("MY_F0001")) }.tone)
    }

    @Test
    fun aTvThatSendsNoThumbnailsIsAskedOnce() = runBlocking {
        start(TEST_TIMEOUTS.copy(listMillis = 300))
        tv.behaviour = tv.behaviour.copy(answerThumbnails = false)
        tv.library.photos += List(30) { "MY_G%04d".format(it) }
        connect()
        assertTrue(loadedLibrary().thumbnails.isEmpty())
        assertEquals(1, tv.requestNames().count { it == "get_thumbnail_list" })
    }

    @Test
    fun aPictureWithoutAThumbnailIsNotWaitedForAgainAfterAChange() = runBlocking {
        start(TEST_TIMEOUTS.copy(listMillis = 300))
        tv.behaviour = tv.behaviour.copy(answerThumbnails = false)
        connect()
        assertTrue(loadedLibrary().thumbnailsDone)
        noticeAfter { controller.library.setInSlideshow(setOf("MY_F0001"), inSlideshow = true) }
        assertTrue(controller.library.state.value.loaded!!.thumbnailsDone, "the tiles would pulse for ever")
        noticeAfter { controller.library.delete(setOf("MY_F0001")) }
        assertTrue(controller.library.state.value.loaded!!.thumbnailsDone, "the tiles would pulse for ever")
    }

    @Test
    fun aDroppedConnectionLeavesTheGridAndNoOldMessage() = runBlocking {
        connect()
        loadedLibrary()
        tv.dropArtChannels()
        controller.state.await { it.connection is ConnectionState.Dropped }
        controller.library.show("MY_F0001")
        val state = controller.library.state.await { !it.busy }
        assertEquals(2, state.loaded?.pictures?.size)
        assertNull(state.notice, "the banner about the connection says it already")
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
        val both = setOf("MY_F0001", "MY_F0002")
        assertEquals(NoticeTone.Done, noticeAfter { controller.library.setInSlideshow(both, true) }.tone)
        assertTrue(controller.library.state.value.loaded!!.pictures.all { it.inSlideshow })
        assertEquals(both, tv.library.favourites.toSet())

        tv.behaviour = tv.behaviour.copy(applyFavourites = false)
        assertEquals(NoticeTone.Failed, noticeAfter { controller.library.setInSlideshow(both, false) }.tone)
        assertTrue(controller.library.state.value.loaded!!.pictures.all { it.inSlideshow })
    }

    @Test
    fun deleteSelectedRemovesThemAndSaysSo() = runBlocking {
        connect()
        loadedLibrary()
        controller.library.toggleSelected("MY_F0001")
        controller.library.toggleSelected("MY_F0002")
        val notice = noticeAfter { controller.library.delete(controller.library.state.value.selected) }
        assertEquals(TvNotice("Deleted 2 pictures", NoticeTone.Done), notice)
        val state = controller.library.state.value
        assertEquals(emptyList(), state.loaded?.pictures)
        assertEquals(emptySet(), state.selected)
        assertEquals(listOf(listOf("MY_F0001", "MY_F0002")), tv.library.deleteRequests)
    }

    @Test
    fun slideshowLoadsTheTvsSettingAndApplies() = runBlocking {
        tv.behaviour = tv.behaviour.copy(apiVersion = "6.0.0.0")
        tv.library.slideshow = FakeArtLibrary.Slideshow("1440", "MY-C0004", "shuffleslideshow")
        connect()
        controller.slideshow.load()
        val loaded = controller.slideshow.state.await { !it.loading && it.reported != null }
        assertEquals(SlideshowReport(SlideshowSource.Picked, 1440, shuffle = true), loaded.reported)
        assertEquals(SlideshowChoice(SlideshowSource.Picked, 1440, shuffle = true), loaded.choice)
        assertFalse(loaded.canApply, "nothing was changed yet")

        controller.slideshow.choose { SlideshowChoice(SlideshowSource.AllPhotos, 15, shuffle = false) }
        assertTrue(controller.slideshow.state.value.canApply)
        controller.slideshow.apply()
        val applied = controller.slideshow.state.await { !it.applying && it.notice != null }
        assertEquals(TvNotice("Slideshow updated", NoticeTone.Done), applied.notice)
        assertFalse(applied.canApply)
        assertEquals(FakeArtLibrary.Slideshow("15", "MY-C0002", "slideshow"), tv.library.slideshow)

        controller.slideshow.choose { it.copy(source = SlideshowSource.Off) }
        controller.slideshow.apply()
        controller.slideshow.state.await { !it.applying && it.reported?.source == SlideshowSource.Off }
        assertEquals("off", tv.library.slideshow.value)
    }

    @Test
    fun aSlideshowChoiceSurvivesTheAnswerItWasMadeDuring() = runBlocking {
        connect()
        controller.slideshow.choose { SlideshowChoice(SlideshowSource.Picked, 60, shuffle = true) }
        controller.slideshow.load()
        val loaded = controller.slideshow.state.await { !it.loading && it.reported != null }
        assertEquals(SlideshowSource.Off, loaded.reported?.source)
        assertEquals(SlideshowChoice(SlideshowSource.Picked, 60, shuffle = true), loaded.choice)
        assertTrue(loaded.canApply)
    }

    @Test
    fun brightnessAndToneAreReadMovedAndSet() = runBlocking {
        connect()
        controller.look.load()
        val read = controller.look.state.await { !it.settings.isEmpty }.settings.look
        assertEquals(ArtLookValue(0, 0..10), read[ArtLookSetting.Brightness])
        assertEquals(ArtLookValue(3, -5..5), read[ArtLookSetting.ColourTone])

        controller.look.move(ArtLookSetting.Brightness, 40)
        assertEquals(10, controller.look.state.value.settings.look.getValue(ArtLookSetting.Brightness).value)
        controller.look.move(ArtLookSetting.Brightness, 4)
        assertEquals(0, tv.library.look["brightness"], "nothing is sent while the finger moves")
        controller.look.apply(ArtLookSetting.Brightness)
        withTimeout(AWAIT_MILLIS) { while (tv.library.look["brightness"] != 4) delay(20) }
    }

    @Test
    fun aToneTheTvDoesNotTakeGoesBackAndIsSaid() = runBlocking {
        start(TEST_TIMEOUTS.copy(requestMillis = 1_000))
        tv.behaviour = tv.behaviour.copy(takesLookSettings = false)
        connect()
        controller.look.load()
        controller.look.state.await { !it.settings.isEmpty }
        controller.look.move(ArtLookSetting.ColourTone, -2)
        controller.look.apply(ArtLookSetting.ColourTone)
        val after = controller.look.state.await { it.notice != null }
        assertEquals(NoticeTone.Unsure, after.notice?.tone)
        assertEquals(3, after.settings.look.getValue(ArtLookSetting.ColourTone).value)
    }

    @Test
    fun aTvWithoutTheseSettingsHasNothingToMove() = runBlocking {
        start(TEST_TIMEOUTS.copy(requestMillis = 1_000))
        tv.behaviour = tv.behaviour.copy(hasLookSettings = false)
        connect()
        controller.look.load()
        withTimeout(AWAIT_MILLIS) { while ("get_artmode_settings" !in tv.requestNames()) delay(20) }
        delay(1_500)
        assertTrue(controller.look.state.value.settings.isEmpty)
        assertNull(controller.look.state.value.notice)
    }

    @Test
    fun aSlideshowOfTheArtStoreCanBeTurnedOff() = runBlocking {
        tv.library.slideshow = FakeArtLibrary.Slideshow("60", "MY-C0008", "slideshow")
        connect()
        controller.slideshow.load()
        val loaded = controller.slideshow.state.await { !it.loading && it.reported != null }
        assertEquals(SlideshowSource.Other, loaded.reported?.source)
        assertTrue(loaded.canApply, "the form says Off, and the TV runs something else")
        controller.slideshow.apply()
        controller.slideshow.state.await { it.reported?.source == SlideshowSource.Off }
        assertEquals("off", tv.library.slideshow.value)
    }

    @Test
    fun sendSeveralUploadsOldestFirstAndAddsToTheSlideshow() = runBlocking {
        platform.exports = listOf(
            KeptExport("/new.jpg", savedAtMillis = 2_000, title = "New"),
            KeptExport("/old.jpg", savedAtMillis = 1_000, title = "Old"),
        )
        connect()
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 2 }
        controller.batch.toggle("/new.jpg")
        controller.batch.toggle("/old.jpg")
        controller.batch.sendSelected()
        val done = controller.batch.state.await { it.progress == null && it.notice != null }
        assertEquals(TvNotice("Sent 2 pictures", NoticeTone.Done), done.notice)
        assertEquals(emptySet(), done.selected)
        val favourites = tv.artRequests.filter { it["request"]?.jsonPrimitive?.content == "change_favorite" }
            .map { it["content_id"]?.jsonPrimitive?.content }
        assertEquals(tv.uploads.map { it.contentId }, favourites)
        // The grid lists them once the batch is done, by name.
        val listed = controller.library.state.await { it.loaded?.pictures?.size == 4 }.loaded!!.pictures
        assertEquals(listOf("New", "Old"), listed.take(2).map { it.displayTitle })
        assertTrue(listed.take(2).all { it.inSlideshow })
    }

    @Test
    fun sendingAPictureTheTvHasDoesNotUploadItAgain() = runBlocking {
        platform.exports = listOf(KeptExport("/one.jpg", savedAtMillis = 1_000))
        connect()
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 1 }
        listOf("Sent 1 picture", "It was on the TV already").forEach { said ->
            controller.batch.toggle("/one.jpg")
            controller.batch.sendSelected()
            val done = controller.batch.state.await { state -> state.progress == null && state.notice != null }
            assertEquals(TvNotice(said, NoticeTone.Done), done.notice)
        }
        assertEquals(1, tv.uploads.size)
    }

    @Test
    fun anExportIsMarkedAsOnTheTvWhileTheTvListsIt() = runBlocking {
        platform.exports = listOf(KeptExport("/one.jpg", 1_000), KeptExport("/two.jpg", 2_000))
        connect()
        loadedLibrary()
        assertEquals(emptySet(), controller.library.state.value.exportsOnTv)
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 2 }
        controller.batch.toggle("/one.jpg")
        controller.batch.sendSelected()
        controller.library.state.await { it.exportsOnTv == setOf("/one.jpg") }

        // Deleted with the remote: the app hears of it with the next list, and the export can be sent again.
        tv.library.photos.remove(tv.uploads.single().contentId)
        controller.library.refresh()
        controller.library.state.await { it.exportsOnTv.isEmpty() }
        Unit
    }

    @Test
    fun whatTheTvHasIsNotLeftTicked() = runBlocking {
        platform.exports = listOf(KeptExport("/one.jpg", 1_000), KeptExport("/two.jpg", 2_000))
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 2 }
        controller.batch.toggle("/one.jpg")
        controller.batch.toggle("/two.jpg")
        controller.batch.leaveOut(setOf("/one.jpg", "/older.jpg"))
        assertEquals(setOf("/two.jpg"), controller.batch.state.value.selected)
    }

    @Test
    fun aBatchSendsAPictureAgainUnlessTheListNamesIt() = runBlocking {
        platform.exports = listOf(KeptExport("/one.jpg", savedAtMillis = 1_000))
        connect()
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 1 }
        // Nobody shows it afterwards, so nobody would notice that "Sent" was not true.
        listOf(null, "", "no list").forEachIndexed { before, list ->
            tv.library.photos.clear()
            tv.behaviour = tv.behaviour.copy(contentListText = list)
            controller.batch.toggle("/one.jpg")
            controller.batch.sendSelected()
            controller.batch.state.await { state -> state.progress == null && state.notice != null }
            assertEquals(before + 1, tv.uploads.size, "list: $list")
        }
    }

    @Test
    fun sendSeveralSaysWhenTheTvKeptOneOutOfTheSlideshow() = runBlocking {
        tv.behaviour = tv.behaviour.copy(applyFavourites = false)
        platform.exports = listOf(KeptExport("/one.jpg", savedAtMillis = 1_000))
        connect()
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 1 }
        controller.batch.toggle("/one.jpg")
        controller.batch.sendSelected()
        val done = controller.batch.state.await { it.progress == null && it.notice != null }
        assertEquals(
            TvNotice("Sent 1 picture. 1 did not go into My picks.", NoticeTone.Unsure),
            done.notice,
        )
    }

    @Test
    fun aBatchThatFailsKeepsTheRestTicked() = runBlocking {
        tv.behaviour = tv.behaviour.copy(refuseTransfer = "-11")
        platform.exports = listOf(KeptExport("/one.jpg", savedAtMillis = 1_000))
        connect()
        controller.batch.loadExports()
        controller.batch.state.await { it.exports.size == 1 }
        controller.batch.toggle("/one.jpg")
        controller.batch.sendSelected()
        val done = controller.batch.state.await { it.progress == null && it.notice != null }
        assertEquals(NoticeTone.Failed, done.notice?.tone)
        // About all that are left, not about "this one".
        val said = "Nothing was sent. The TV is full. Delete some pictures there, then send the rest."
        assertEquals(said, done.notice?.message)
        assertEquals(setOf("/one.jpg"), done.selected)
    }

    @Test
    fun forgettingTheTvClearsWhatItShowed() = runBlocking {
        connect()
        loadedLibrary()
        controller.slideshow.load()
        controller.slideshow.state.await { it.reported != null }
        controller.forget()
        controller.library.state.await { it.listing == LibraryListing.Idle }
        controller.slideshow.state.await { it.reported == null && !it.loading }
        Unit
    }
}
