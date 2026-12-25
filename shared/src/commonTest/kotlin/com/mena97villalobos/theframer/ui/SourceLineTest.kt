package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.gallery.ArtSource
import com.mena97villalobos.theframer.gallery.fullName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The gallery's sources come and go, so nothing here names one: the tests ask what is true of any set.
class SourceLineTest {
    @Test
    fun aMuseumWithSeveralKindsIsOneLineThatNamesThemAll() {
        val several = ArtSource.entries.groupBy { it.creditName }.values.first { it.size > 1 }
        val line = sourceLines(several).single()
        assertEquals(several.first().fullName, line.name)
        val detail = line.detail.lowercase()
        several.forEach { assertTrue(it.kind.label.lowercase() in detail, "${it.kind.label} in: ${line.detail}") }
    }

    @Test
    fun everySourceIsNamedOnceWithItsLicence() {
        val lines = sourceLines(ArtSource.entries).associateBy { it.name }
        assertEquals(ArtSource.entries.map { it.fullName }.toSet(), lines.keys)
        ArtSource.entries.forEach { source ->
            val detail = lines.getValue(source.fullName).detail
            assertTrue(source.license in detail, "${source.name}: $detail")
        }
    }

    @Test
    fun aLicenceSharedByAllItsKindsIsSaidOnce() {
        ArtSource.entries.groupBy { it.creditName }.values.forEach { same ->
            val license = same.map { it.license }.distinct().singleOrNull() ?: return@forEach
            assertEquals(2, sourceLines(same).single().detail.split(license).size, same.first().creditName)
        }
    }
}
