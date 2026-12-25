package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import kotlin.test.Test
import kotlin.test.assertEquals

class TvBatchNoticeTest {
    private val sent = PlacedPicture("MY_F0001", Placement.Uploaded)
    private val there = PlacedPicture("MY_F0002", Placement.Listed)
    private val busy = FrameTvException.TvError("send_image", "-10")

    private fun done(vararg placed: PlacedPicture) = batchNotice(placed.toList(), placed.size, 0, null)

    @Test
    fun aPictureTheTvHadIsNotCountedAsSent() {
        assertEquals(TvNotice("Sent 2 pictures", NoticeTone.Done), done(sent, sent))
        assertEquals(TvNotice("Sent 1 picture. 1 was on the TV already.", NoticeTone.Done), done(sent, there))
        assertEquals(TvNotice("Sent 1 picture. 2 were on the TV already.", NoticeTone.Done), done(sent, there, there))
        assertEquals(TvNotice("It was on the TV already", NoticeTone.Done), done(there))
        assertEquals(TvNotice("They were all on the TV already", NoticeTone.Done), done(there, there))
    }

    @Test
    fun whatDidNotGoIntoMyPicksIsSaid() {
        assertEquals(
            TvNotice("Sent 2 pictures. 1 did not go into My picks.", NoticeTone.Unsure),
            batchNotice(listOf(sent, sent), total = 2, missing = 1, failure = null),
        )
        assertEquals(
            TvNotice("Sent 1 picture. Could not check that they are in My picks.", NoticeTone.Unsure),
            batchNotice(listOf(sent), total = 1, missing = -1, failure = null),
        )
    }

    @Test
    fun aBatchThatStoppedCountsWhatWasLeftToSend() {
        assertEquals(
            TvNotice("Nothing was sent. The TV is busy. Try again in a moment.", NoticeTone.Failed),
            batchNotice(listOf(there), total = 2, missing = 0, failure = busy),
        )
        assertEquals(
            TvNotice("Sent 1 of 3 pictures, then stopped. The TV is busy. Try again in a moment.", NoticeTone.Failed),
            batchNotice(listOf(there, sent), total = 4, missing = 0, failure = busy),
        )
    }
}
