package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GalleryThemeTest {
    @Test
    fun themesOfTheKindOnTheScreenComeFirst() {
        val kinds = GalleryKind.entries
        kinds.forEach { kind ->
            val order = themesFor(kind, kinds).map { it.start.kind == kind }
            assertEquals(order.sortedDescending(), order, "Not first for $kind")
        }
    }

    @Test
    fun aThemeWithoutASourceIsNotOffered() {
        val shown = themesFor(GalleryKind.Paintings, listOf(GalleryKind.Paintings))
        assertTrue(shown.isNotEmpty() && shown.all { it.start.kind == GalleryKind.Paintings })
    }

    @Test
    fun noTwoThemesShareALabelAndEveryOneSearchesForSomething() {
        assertEquals(galleryThemes.size, galleryThemes.map { it.label }.toSet().size)
        assertTrue(galleryThemes.none { it.start.query.isBlank() })
    }
}
