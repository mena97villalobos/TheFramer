package com.mena97villalobos.theframer.tv.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val SENT = "2026:12:25 03:00:00"

class KnownPicturesTest {
    private fun picture(id: String, date: String? = null, category: String = ArtCategory.MY_PHOTOS) =
        TvArtItem(id, category, width = 3840, height = 2160, imageDate = date)

    @Test
    fun theUploadIsTheOneWithItsDate() {
        val list = listOf(picture("A", "2026:12:19 12:00:00"), picture("B", SENT), picture("B", SENT, "MY-C0004"))
        assertEquals("B", KnownPictures().findUpload(list, SENT))
    }

    @Test
    fun aNewPictureWithAnotherDateCountsOnlyAgainstAnEarlierList() {
        val before = listOf(picture("A"))
        val after = before + picture("B", "0001:01:01 00:00:00")
        assertNull(KnownPictures().findUpload(after, SENT))
        assertEquals("B", KnownPictures().apply { addAll(before) }.findUpload(after, SENT))
    }

    @Test
    fun severalNewPicturesAreNoAnswer() {
        val known = KnownPictures().apply { addAll(emptyList()) }
        assertNull(known.findUpload(listOf(picture("A"), picture("B")), SENT))
        assertNull(known.findUpload(listOf(picture("A", SENT), picture("B", SENT)), SENT))
    }

    @Test
    fun aPictureKnownBeforeIsNeverTheUpload() {
        val known = KnownPictures().apply { add("A") }
        assertNull(known.findUpload(listOf(picture("A", SENT)), SENT))
    }
}
