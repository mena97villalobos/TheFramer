package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GalleryCollectionsTest {
    @Test
    fun everyKindHasASourceAndTheChipsKeepTheirOrder() {
        assertEquals(GalleryKind.entries.toList(), availableKinds())
    }

    @Test
    fun everySourceOnOfferIsAnsweredByItsOwnCollection() {
        val sources = availableSources()

        assertEquals(sources, sources.map { collectionFor(it).source })
    }

    @Test
    fun aSourceThatCannotAnswerIsNotOffered() {
        // SMK's API accepts no connections, and the Smithsonian's needs a key, which no test sets.
        assertTrue(availableSources().none { it == ArtSource.Smk || it == ArtSource.Smithsonian })
    }
}
