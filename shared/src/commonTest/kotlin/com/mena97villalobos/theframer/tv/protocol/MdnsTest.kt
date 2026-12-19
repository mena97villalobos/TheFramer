package com.mena97villalobos.theframer.tv.protocol

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MdnsTest {
    private val serviceName = byteArrayOf(11) + "_samsungmsf".encodeToByteArray() +
        byteArrayOf(4) + "_tcp".encodeToByteArray() + byteArrayOf(5) + "local".encodeToByteArray() + byteArrayOf(0)

    @Test
    fun queryAsksOnceForThePtrRecordOfTheService() {
        val header = byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0)
        val typeAndClass = byteArrayOf(0, 12, 0, 1)
        assertContentEquals(header + serviceName + typeAndClass, mdnsPtrQuery())
    }

    @Test
    fun responseNamingTheServiceIsAnAnswer() {
        assertTrue(isMdnsAnswerFor(response(answers = 1, body = serviceName)))
    }

    @Test
    fun recordsInTheAdditionalSectionAlsoCount() {
        assertTrue(isMdnsAnswerFor(response(answers = 0, additional = 1, body = serviceName)))
    }

    @Test
    fun ourOwnQueryIsNotAnAnswer() {
        assertFalse(isMdnsAnswerFor(mdnsPtrQuery()))
    }

    @Test
    fun answersForOtherServicesAreIgnored() {
        val airplay = byteArrayOf(8) + "_airplay".encodeToByteArray() + byteArrayOf(4) + "_tcp".encodeToByteArray()
        assertFalse(isMdnsAnswerFor(response(answers = 1, body = airplay)))
    }

    @Test
    fun emptyAndShortPacketsAreIgnored() {
        assertFalse(isMdnsAnswerFor(response(answers = 0, body = serviceName)))
        assertFalse(isMdnsAnswerFor(byteArrayOf(0, 0, 0x84.toByte())))
    }

    @Test
    fun bytesPastTheReceivedLengthAreNotRead() {
        val packet = response(answers = 1, body = serviceName)
        assertFalse(isMdnsAnswerFor(packet, length = 14))
    }

    private fun response(answers: Int, additional: Int = 0, body: ByteArray): ByteArray =
        byteArrayOf(0, 0, 0x84.toByte(), 0, 0, 0, 0, answers.toByte(), 0, 0, 0, additional.toByte()) + body
}
