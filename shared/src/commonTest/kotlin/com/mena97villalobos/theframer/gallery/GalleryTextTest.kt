package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.gallery.ArtSource.Chicago
import com.mena97villalobos.theframer.gallery.ArtSource.Cleveland
import com.mena97villalobos.theframer.gallery.ArtSource.Met
import com.mena97villalobos.theframer.gallery.GalleryKind.Paintings
import com.mena97villalobos.theframer.gallery.GalleryKind.Space
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GalleryTextTest {
    private val one = works(Chicago, 1..1)
    private val many = works(Chicago, 1..48)

    @Test
    fun theLineOverThePicturesCountsThemAndWhoIsStillAsked() {
        assertEquals("48 pictures", FeedState(many).resultsLine(Paintings))
        assertEquals("1 picture", FeedState(one).resultsLine(Paintings))
        assertEquals("Asking 2 museums", FeedState(asking = setOf(Met, Chicago)).resultsLine(Paintings))
        assertEquals("48 pictures, asking 1 more museum", FeedState(many, asking = setOf(Met)).resultsLine(Paintings))
        val space = FeedState(many, asking = setOf(ArtSource.Eso, ArtSource.Nasa))
        assertEquals("48 pictures, asking 2 more archives", space.resultsLine(Space))
    }

    @Test
    fun theLineNamesTheSearchWhereNoFieldShowsIt() {
        assertEquals("48 pictures for \"monet\"", FeedState(many).resultsLine(Paintings, "monet"))
        val waiting = FeedState(asking = setOf(Met, Chicago))
        assertEquals("Asking 2 museums for \"monet\"", waiting.resultsLine(Paintings, "monet"))
        val both = FeedState(many, asking = setOf(Met))
        assertEquals("48 pictures for \"monet\", asking 1 more museum", both.resultsLine(Paintings, "monet"))
    }

    @Test
    fun saysWhoDidNotAnswerAndHowManyWorksAreMissing() {
        assertNull(FeedState(many).notice(Paintings))
        val met = mapOf(Met to GalleryError.Server)
        assertEquals("The Metropolitan Museum of Art did not answer.", FeedState(many, failed = met).notice(Paintings))
        val both = met + (Cleveland to GalleryError.Timeout)
        assertEquals("2 museums did not answer.", FeedState(many, failed = both).notice(Paintings))
        assertEquals("1 picture did not load.", FeedState(many, missing = 1).notice(Paintings))
        assertEquals(
            "2 museums did not answer. 5 pictures did not load.",
            FeedState(many, failed = both, missing = 5).notice(Paintings),
        )
    }

    @Test
    fun fullNamesLeaveOutTheWordsOfTheCreditLine() {
        assertEquals("The Cleveland Museum of Art", Cleveland.fullName)
        assertEquals("Smithsonian", ArtSource.Smithsonian.fullName)
        assertEquals("Rijksmuseum, Amsterdam", ArtSource.Rijksmuseum.fullName)
    }

    @Test
    fun noSourceSharesItsFullNameWithAnotherOfItsKind() {
        ArtSource.entries.groupBy { it.kind }.values.forEach { sources ->
            assertEquals(sources.size, sources.map { it.fullName }.toSet().size, "Two alike among $sources")
        }
    }

    @Test
    fun nothingFoundIsSaidOnlyWhenEveryoneCouldBeAsked() {
        val failed = mapOf(Met to GalleryError.Network)
        assertEquals(FeedPhase.Loading, FeedState(asking = setOf(Met)).phase(online = true))
        assertEquals(FeedPhase.NothingFound, FeedState().phase(online = true))
        assertEquals(FeedPhase.NothingFound, FeedState(failed = failed).phase(online = true))
        assertEquals(FeedPhase.Offline, FeedState(failed = failed).phase(online = false))
        assertEquals(FeedPhase.NoAnswer, FeedState(failed = failed, allFailed = true).phase(online = true))
        assertEquals(FeedPhase.Pictures, FeedState(one, failed = failed).phase(online = false))
    }
}
