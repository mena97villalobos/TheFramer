package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.TextStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val TV = "uuid:living-room"

class TvSendLogTest {
    private var file: String? = null
    private val store = object : TextStore {
        override suspend fun read() = file

        override suspend fun write(text: String) {
            file = text
        }
    }
    private val olive = SentPicture(TV, "MY_F0001", "/exports/a.jpg", "Olive Trees", "Vincent van Gogh")

    @Test
    fun whatWasSentIsKnownAfterARestart() = runTest {
        TvSendLog(store).add(olive)
        val later = TvSendLog(store)
        assertEquals("MY_F0001", later.contentId(TV, "/exports/a.jpg"))
        assertEquals(mapOf("MY_F0001" to olive), later.sentTo(TV))
    }

    @Test
    fun anotherTvHasItsOwnPictures() = runTest {
        val log = TvSendLog(store)
        log.add(olive)
        assertNull(log.contentId("uuid:bedroom", "/exports/a.jpg"))
        assertEquals(emptyMap(), log.sentTo("uuid:bedroom"))
    }

    @Test
    fun aNewCopyOfAnExportReplacesTheOldOne() = runTest {
        val log = TvSendLog(store)
        log.add(olive)
        log.add(olive.copy(contentId = "MY_F0002"))
        assertEquals("MY_F0002", log.contentId(TV, "/exports/a.jpg"))
        assertEquals(setOf("MY_F0002"), log.sentTo(TV).keys)
    }

    @Test
    fun aDeletedPictureIsForgotten() = runTest {
        val log = TvSendLog(store)
        log.add(olive)
        log.remove(TV, setOf("MY_F0001"))
        assertNull(TvSendLog(store).contentId(TV, "/exports/a.jpg"))
    }

    @Test
    fun aFileThatCannotBeReadIsAnEmptyLogAndABrokenEntryCostsOnlyItself() = runTest {
        file = "half a fi"
        assertEquals(emptyMap(), TvSendLog(store).sentTo(TV))
        file = """[{"tvKey":"$TV"},{"tvKey":"$TV","contentId":"MY_F0001","path":"/exports/a.jpg","later":1}]"""
        assertEquals("MY_F0001", TvSendLog(store).contentId(TV, "/exports/a.jpg"))
    }
}
