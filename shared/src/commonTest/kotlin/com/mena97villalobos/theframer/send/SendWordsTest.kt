package com.mena97villalobos.theframer.send

import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvOutcome
import com.mena97villalobos.theframer.tv.TvPresence
import com.mena97villalobos.theframer.tv.TvStep
import com.mena97villalobos.theframer.tv.UNNAMED_TV
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val ready = TvLinkStatus.Ready("Living room Frame")

class SendWordsTest {
    private fun moment(stage: SendStage, tv: TvLinkStatus = ready, reachable: Boolean = true) =
        sendMoment(SendProgress("Olive Trees", null, stage), tv, reachable)

    private fun closed(stage: SendStage, title: String = "Olive Trees") =
        closedSendLine(SendProgress(title, null, stage, open = false))

    @Test
    fun theTitleNamesTheTvAsSoonAsThereIsOne() {
        assertEquals("Sending to Living room Frame", moment(SendStage.Preparing).title)
        assertEquals("Sending to your TV", moment(SendStage.Preparing, TvLinkStatus.None).title)
        assertEquals("Sending to your TV", moment(SendStage.Preparing, TvLinkStatus.Away(UNNAMED_TV)).title)
        val away = TvLinkStatus.Away("Living room Frame")
        assertEquals("Sending to Living room Frame", moment(SendStage.OnTheWay(TvStep.Connecting(false)), away).title)
    }

    @Test
    fun theStepsGoForwardAndTheUploadCounts() {
        val steps = listOf(
            SendStage.Preparing,
            SendStage.OnTheWay(TvStep.Connecting(needsAllow = false)),
            SendStage.OnTheWay(TvStep.Sending(0.427f)),
            SendStage.OnTheWay(TvStep.Showing),
        ).map { moment(it) }
        assertEquals(listOf<Int?>(0, 1, 2, 3), steps.map { it.step })
        assertEquals(listOf("Getting the picture", "Connecting", "Sending 42%", "Showing it"), steps.map { it.line })
    }

    @Test
    fun theAllowPromptTakesTheTitle() {
        val allow = moment(SendStage.OnTheWay(TvStep.Connecting(needsAllow = true)))
        assertEquals("Press Allow on the TV", allow.title)
        assertEquals("It waits about 30 seconds.", allow.line)
        assertTrue(allow.canCancel)
    }

    @Test
    fun nothingIsCancelledOnceTheTvIsShowingIt() {
        assertTrue(moment(SendStage.OnTheWay(TvStep.Sending(1f))).canCancel)
        assertFalse(moment(SendStage.OnTheWay(TvStep.Showing)).canCancel)
        assertFalse(moment(SendStage.Ended(TvOutcome.Shown)).canCancel)
    }

    @Test
    fun anUnconfirmedPictureIsNotSaidToBeOnTheTv() {
        val shown = moment(SendStage.Ended(TvOutcome.Shown))
        assertEquals("On your TV" to "Olive Trees is on Living room Frame.", shown.title to shown.line)
        val unconfirmed = moment(SendStage.Ended(TvOutcome.Unconfirmed))
        assertEquals("Sent", unconfirmed.title)
        assertEquals(listOf(SendAction.Done, SendAction.ShowAgain), unconfirmed.actions)
    }

    @Test
    fun aFailureSaysWhichPartFailed() {
        val reason = "A transfer between the phone and the TV failed midway. Try again."
        val lost = SendStage.Ended(TvOutcome.Failed(reason, onTv = false))
        assertEquals("The picture did not arrive" to reason, moment(lost).run { title to line })
        val notShown = SendStage.Ended(TvOutcome.Failed("The TV refused.", onTv = true))
        assertEquals("The TV did not show it", moment(notShown).title)
        val silent = TvLinkStatus.Away("Living room Frame", problem = reason, presence = TvPresence.NotFound)
        assertEquals("Living room Frame did not answer", moment(lost, silent).title)
        assertEquals("TheFramer cannot reach your Wi-Fi devices", moment(lost, silent, reachable = false).title)
    }

    @Test
    fun aPictureThatCouldNotBePreparedIsNotBlamedOnTheTv() {
        val silent = TvLinkStatus.Away("Living room Frame", presence = TvPresence.NotFound)
        val offline = moment(SendStage.NotPrepared("Check the connection."), silent)
        assertEquals("Could not get the picture" to "Check the connection.", offline.title to offline.line)
    }

    @Test
    fun theBannerFollowsAClosedSend() {
        assertEquals("Sending Olive Trees", closed(SendStage.Preparing))
        assertEquals("Sending Olive Trees, 42%", closed(SendStage.OnTheWay(TvStep.Sending(0.427f))))
        assertEquals("Sending your photo", closed(SendStage.OnTheWay(TvStep.Showing), title = "Your photo"))
        assertEquals("Sending the earlier picture", closed(SendStage.Preparing, title = "Earlier picture"))
        assertEquals(
            "Olive Trees is sent as soon as the TV is connected.",
            closed(SendStage.Ended(TvOutcome.NoTv)),
        )
    }

    @Test
    fun thereIsNoBannerWhileTheSheetIsOpenOrNothingIsSent() {
        assertNull(closedSendLine(null))
        assertNull(closedSendLine(SendProgress("Olive Trees", null, SendStage.Preparing, open = true)))
    }
}
