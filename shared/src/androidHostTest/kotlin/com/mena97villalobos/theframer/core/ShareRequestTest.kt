package com.mena97villalobos.theframer.core

import android.content.Intent
import kotlin.test.Test
import kotlin.test.assertEquals

private const val PHOTO = "content://media/external/images/media/42"

class ShareRequestTest {
    private val onlyPictures = ShareRequest.Refused("TheFramer can only open pictures.")

    @Test
    fun openingTheAppIsNotAShare() {
        assertEquals(ShareRequest.None, shareRequest(Intent.ACTION_MAIN, emptyList()))
        assertEquals(ShareRequest.None, shareRequest(null, listOf(PHOTO)))
    }

    @Test
    fun onePictureIsTakenWhicheverWayItIsSent() {
        assertEquals(ShareRequest.Picture(PHOTO), shareRequest(Intent.ACTION_SEND, listOf(PHOTO)))
        assertEquals(ShareRequest.Picture(PHOTO), shareRequest(Intent.ACTION_SEND_MULTIPLE, listOf(PHOTO)))
    }

    @Test
    fun severalPicturesAreRefusedWithTheReason() {
        val several = shareRequest(Intent.ACTION_SEND_MULTIPLE, listOf(PHOTO, "$PHOTO/2"))
        assertEquals(ShareRequest.Refused("TheFramer can only open one picture at a time."), several)
    }

    @Test
    fun textAndAddressesOfFilesAreNotPictures() {
        assertEquals(onlyPictures, shareRequest(Intent.ACTION_SEND, emptyList()))
        val ownFile = "file:///data/data/com.mena97villalobos.theframer/shared_prefs/theframer_tv.xml"
        assertEquals(onlyPictures, shareRequest(Intent.ACTION_SEND, listOf(ownFile)))
        assertEquals(onlyPictures, shareRequest(Intent.ACTION_SEND, listOf("https://example.org/a.jpg")))
    }
}
