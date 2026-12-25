package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GalleryThemeTest {
    @Test
    fun themesThatWorkInTheKindOnTheScreenComeFirst() {
        GalleryKind.entries.forEach { kind ->
            val order = themesFor(kind, ArtSource.entries).map { kind in it.kinds }
            assertEquals(order.sortedDescending(), order, "Not first for $kind")
            assertTrue(order.first(), "Nothing for $kind")
        }
    }

    @Test
    fun aThemeNobodyCanAnswerIsNotOffered() {
        val paintings = themesFor(GalleryKind.Paintings, listOf(ArtSource.Chicago))
        assertTrue(paintings.isNotEmpty() && paintings.all { it.start.kind == GalleryKind.Paintings })
        val space = themesFor(GalleryKind.Space, listOf(ArtSource.Nasa))
        assertTrue(space.isNotEmpty() && space.all { it.start.source == null })
    }

    @Test
    fun everyThemeHasItsOwnLabelAndSomethingToAskFor() {
        assertEquals(galleryThemes.size, galleryThemes.map { it.label }.toSet().size)
        assertTrue(galleryThemes.all { it.start.query.isNotBlank() || it.start.source != null })
        assertTrue(galleryThemes.all { it.start.kind in it.kinds })
    }

    @Test
    fun aKindWithoutASearchIsNoTheme() {
        GalleryKind.entries.forEach { kind ->
            assertFalse(galleryThemes.any { it.isShownBy(FeedRequest(kind)) }, "A theme is lit on $kind")
        }
    }
}
