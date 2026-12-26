package com.mena97villalobos.theframer.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LicencesTest {
    @Test
    fun everyLicenceShipsWithItsText() {
        val starts = mapOf(
            Licence.Apache to "Apache License",
            Licence.OpenFont to "SIL OPEN FONT LICENSE",
            Licence.Slf4j to "Permission is hereby granted",
        )
        Licence.entries.forEach { licence ->
            val text = File("src/androidMain/assets/licences/${licence.file}").readText()
            assertTrue(starts.getValue(licence) in text, licence.label)
        }
        assertEquals(Licence.entries.toSet(), appParts.map { it.licence }.toSet())
    }

    @Test
    fun aParagraphBecomesOneLineAndAHeadingStaysOne() {
        val heading = listOf("PREAMBLE", "The goals of", "  this licence")
        val item = listOf(" ", "1) One", "more.", "")
        val text = (listOf("Copyright (c) A", "") + heading + item).joinToString("\n")
        val expected = listOf("Copyright (c) A", "", "PREAMBLE", "The goals of this licence", "", "1) One more.")
        assertEquals(expected, unwrapped(text).lines())
    }
}
