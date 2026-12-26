package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.fake.FakeArtLibrary
import com.mena97villalobos.theframer.tv.fake.FakeFrameTv
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.TvEndpoint
import com.mena97villalobos.theframer.tv.protocol.TvMat
import com.mena97villalobos.theframer.tv.protocol.TvMatColour
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WAIT_MILLIS = 20_000L

/** Art mode, the screen's timer, and the TV's own mats and filters, driven through TvController against the fake TV. */
class TvTouchesFlowTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9, 9, 0xFF.toByte(), 0xD9.toByte())
    private val picture = "MY_F0001"
    private val colours = mutableListOf<TvMatColour>()

    /** The setters of a real TV may stay silent, and so do the fake's. */
    private val impatient = TEST_TIMEOUTS.copy(requestMillis = 1_000)
    private lateinit var tv: FakeFrameTv
    private lateinit var scope: CoroutineScope
    private lateinit var controller: TvController

    @BeforeTest
    fun setUp() {
        tv = FakeFrameTv().start()
        tv.behaviour = tv.behaviour.copy(apiVersion = "6.0.0.0")
        tv.library.photos += picture
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        start()
    }

    private fun start(timeouts: FrameTvTimeouts = impatient) {
        val platform = TestPlatform(jpeg, timeouts = timeouts)
        controller = TvController(platform, scope, onMatColours = { colours += it }) { host, _ ->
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
        withTimeout(WAIT_MILLIS) { first(predicate) }

    private suspend fun connect() {
        controller.onPlainConnection(true)
        controller.connect("127.0.0.1")
        val now = controller.state.await {
            it.connection is ConnectionState.Connected || it.connection is ConnectionState.Failed
        }.connection
        assertIs<ConnectionState.Connected>(now, "connect failed: $now")
    }

    private suspend fun connectAndRead() {
        connect()
        controller.refresh()
        controller.library.state.await { it.loaded?.thumbnailsDone == true }
        controller.mats.state.await { it.mats != null && it.filters.isNotEmpty() }
    }

    private suspend fun noticeAfter(action: () -> Unit): TvNotice {
        action()
        return controller.library.state.await { !it.busy && it.notice != null }.notice!!
    }

    private fun pictureNow() = controller.library.state.value.loaded!!.pictures.single()

    @Test
    fun artModeSaysWhatShowsAndGoesOffAndOn() = runBlocking {
        tv.library.current = picture
        connect()
        assertEquals(true, controller.artMode.state.value.isOn, "the connection told it")
        controller.artMode.load()
        assertEquals(picture, controller.artMode.state.await { it.current != null }.showing)

        controller.artMode.switch(on = false)
        val off = controller.artMode.state.await { !it.switching }
        assertEquals("off", tv.behaviour.artMode)
        assertEquals(false, off.isOn)
        assertNull(off.showing, "nothing shows while it is off")
        assertNull(off.notice)

        controller.artMode.switch(on = true)
        assertEquals(true, controller.artMode.state.await { !it.switching }.isOn)
    }

    @Test
    fun aTvThatDoesNotSwitchIsSaidTo() = runBlocking {
        tv.behaviour = tv.behaviour.copy(takesArtMode = false)
        connect()
        controller.artMode.switch(on = false)
        val after = controller.artMode.state.await { !it.switching }
        assertEquals(true, after.isOn)
        assertEquals(NoticeTone.Unsure, after.notice?.tone)
    }

    @Test
    fun showingAPictureMovesTheMark() = runBlocking {
        tv.behaviour = tv.behaviour.copy(answerSelect = true)
        connectAndRead()
        assertEquals(FakeArtLibrary.STORE_ART, controller.artMode.state.await { it.current != null }.showing)
        controller.library.show(picture)
        assertEquals(picture, controller.artMode.state.await { it.showing == picture }.showing)
    }

    @Test
    fun theTimerAndTheRoomLightAreSetWithoutAWordFromTheTv() = runBlocking {
        connect()
        controller.look.load()
        val read = controller.look.state.await { !it.settings.isEmpty }.settings
        assertNull(read.sleep?.minutes)
        assertEquals(listOf(5, 15, 30, 60, 120, 240), read.sleep?.options)
        assertEquals(false, read.roomLight)

        controller.look.sleepAfter(30)
        withTimeout(WAIT_MILLIS) { while (tv.library.sleep != "30") delay(20) }
        delay(1_500)
        controller.look.sleepAfter(null)
        withTimeout(WAIT_MILLIS) { while (tv.library.sleep != "off") delay(20) }
        delay(1_500)
        controller.look.followRoomLight(true)
        withTimeout(WAIT_MILLIS) { while (tv.library.roomLight != "on") delay(20) }
        delay(1_500)
        val now = controller.look.state.value
        assertNull(now.notice)
        assertEquals(true, now.settings.roomLight)
    }

    @Test
    fun aTimerTheTvDoesNotTakeGoesBack() = runBlocking {
        tv.behaviour = tv.behaviour.copy(takesLookSettings = false)
        connect()
        controller.look.load()
        controller.look.state.await { !it.settings.isEmpty }
        controller.look.sleepAfter(5)
        val after = controller.look.state.await { it.notice != null }
        assertNull(after.settings.sleep?.minutes)
        assertEquals(NoticeTone.Unsure, after.notice?.tone)
    }

    @Test
    fun aMatGoesAroundThePictureAndAwayAgain() = runBlocking {
        connectAndRead()
        assertNull(pictureNow().mat)
        val mat = TvMat("modern", "polar")
        assertEquals(NoticeTone.Done, noticeAfter { controller.mats.setMat(picture, mat) }.tone)
        assertEquals("modern_polar", tv.library.mats[picture])
        assertEquals(mat, pictureNow().mat)

        controller.library.clearNotice()
        assertEquals("The TV took the mat away", noticeAfter { controller.mats.setMat(picture, null) }.message)
        assertEquals("none", tv.library.mats[picture])
    }

    @Test
    fun aMatTheTvRefusesIsSaid() = runBlocking {
        tv.behaviour = tv.behaviour.copy(refuseMats = true)
        connectAndRead()
        val notice = noticeAfter { controller.mats.setMat(picture, TvMat("mix", "navy")) }
        assertEquals(NoticeTone.Failed, notice.tone)
        assertNull(pictureNow().mat)
    }

    @Test
    fun theColoursOfTheMatsAreHandedOn() = runBlocking {
        connectAndRead()
        assertEquals(16, colours.size)
        assertEquals(0xFFF0EEEC.toInt(), colours.single { it.name == "polar" }.argb)
    }

    @Test
    fun aFilterIsChosenByItsPreview() = runBlocking {
        connectAndRead()
        controller.mats.loadPreviews()
        val state = controller.mats.state.await { it.previewsDone }
        assertEquals(listOf("None", "Aqua", "ArtDeco", "Ink", "Wash", "Pastel", "Feuve"), state.filters)
        assertEquals(state.filters.toSet(), state.previews.keys)
        assertContentEquals(
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + "Ink".encodeToByteArray() +
                byteArrayOf(0xFF.toByte(), 0xD9.toByte()),
            state.previews["Ink"],
        )
        assertEquals(NoticeTone.Done, noticeAfter { controller.mats.setFilter(picture, "Ink") }.tone)
        assertEquals("Ink", tv.library.filters[picture])
        assertEquals("Ink", controller.library.state.value.filters[picture])
    }

    @Test
    fun aFilterTheTvIsSilentAboutIsNotCalledDone() = runBlocking {
        tv.behaviour = tv.behaviour.copy(answerFilter = false)
        connectAndRead()
        assertEquals(NoticeTone.Unsure, noticeAfter { controller.mats.setFilter(picture, "Wash") }.tone)
    }

    @Test
    fun freeSpaceComesFromArtApi6AndOlderTvsAreNotAsked() = runBlocking {
        connectAndRead()
        assertEquals(FakeArtLibrary.FREE_BYTES, controller.library.state.await { it.freeBytes != null }.freeBytes)
        // After a delete it is asked again, over the same connection.
        assertEquals(NoticeTone.Done, noticeAfter { controller.library.delete(setOf(picture)) }.tone)
        assertEquals(2, tv.requestNames().count { it == "get_myphoto_available_memory" })
        assertEquals("3.2 GB", sizeLabel(FakeArtLibrary.FREE_BYTES))
        assertEquals("820 MB", sizeLabel(820_400_000))
    }

    @Test
    fun anOlderTvWithoutAnyOfThisStillListsItsPictures() = runBlocking {
        tv.behaviour = tv.behaviour.copy(apiVersion = "4.3.4.0", hasMats = false, hasLookSettings = false)
        connect()
        controller.refresh()
        controller.library.state.await { it.loaded?.thumbnailsDone == true }
        withTimeout(WAIT_MILLIS) { while ("get_photo_filter_list" !in tv.requestNames()) delay(20) }
        delay(1_500)
        assertNull(controller.library.state.value.freeBytes)
        assertTrue("get_myphoto_available_memory" !in tv.requestNames())
        assertEquals(TvMatState(), controller.mats.state.value)
        assertTrue(colours.isEmpty())
    }

    @Test
    fun forgettingTheTvForgetsWhatItCanDo() = runBlocking {
        connectAndRead()
        controller.forget()
        controller.mats.state.await { it == TvMatState() }
        controller.artMode.state.await { it == TvArtModeState() }
        Unit
    }
}
