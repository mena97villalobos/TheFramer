package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArtLibraryParsingTest {
    private fun reply(vararg fields: Pair<String, String>) =
        ArtReply(buildJsonObject { fields.forEach { (key, value) -> put(key, value) } })

    @Test
    fun contentListReadsTheDocumentedShape() {
        // The fields a 2022 Frame sends, as the samsungframetv project documents them, with made-up values.
        val list =
            """[{"content_id": "SAM-S0001", "category_id": "MY-C0008", "slideshow": "true", "matte_id": "none",""" +
                """ "width": 3840, "height": 2160, "image_date": "", "content_type": "server"},""" +
                """ {"content_id": "MY_F0020", "category_id": "MY-C0002", "width": 3838, "height": 2160,""" +
                """ "image_date": "2021:02:03 04:05:06", "content_type": "usb"}, {"category_id": "MY-C0002"}]"""
        val items = parseContentList(reply("content_list" to list))
        assertEquals(listOf("SAM-S0001", "MY_F0020"), items.map { it.contentId })
        assertNull(items[0].imageDate)
        assertEquals(3838, items[1].width)
        assertEquals("2021:02:03 04:05:06", items[1].imageDate)
    }

    @Test
    fun anEmptyListIsEmptyButAMissingOrBrokenOneIsNot() {
        assertTrue(parseContentList(reply("content_list" to "")).isEmpty())
        assertTrue(parseContentList(reply("content_list" to "[]")).isEmpty())
        assertFailsWith<FrameTvException.Protocol> { parseContentList(reply()) }
        assertFailsWith<FrameTvException.Protocol> { parseContentList(reply("content_list" to "not json")) }
    }

    @Test
    fun htmlEntitiesAreDecoded() {
        val list = """[{&#34;content_id&#34;: &#34;MY_F0001&#34;, &#34;category_id&#34;: &#34;MY-C0002&#34;}]"""
        assertEquals(listOf("MY_F0001"), parseContentList(reply("content_list" to list)).map { it.contentId })
        assertEquals(
            listOf(3, 15),
            parseSlideshowIntervals(reply("slideshow_interval" to "[&#34;3&#34;, &#34;15&#34;]")),
        )
    }

    @Test
    fun intervalsReadAsMinutes() {
        assertEquals(
            listOf(3, 15, 60, 720, 1440, 10080),
            parseSlideshowIntervals(reply("slideshow_interval" to """["3", "15", "60", "720", "1440", "10080"]""")),
        )
    }

    @Test
    fun slideshowStatusAsDocumented() {
        val status = parseSlideshowStatus(
            reply(
                "value" to "1440",
                "category_id" to "MY-C0004",
                "current_content_id" to "SAM-S0001",
                "type" to "shuffleslideshow",
            ),
        )
        assertEquals(SlideshowStatus(1440, "MY-C0004", shuffle = true, currentContentId = "SAM-S0001"), status)
        assertNull(parseSlideshowStatus(reply("value" to "off", "type" to "slideshow")).minutes)
    }

    @Test
    fun theLookOfArtModeAsDocumented() {
        // The fields a 2022 Frame sends, as the samsungframetv project documents them.
        val data = """[{"item": "brightness", "value": "0", "min": "0", "max": "10"},""" +
            """ {"item": "color_temperature", "value": "3", "min": "-5", "max": "5"},""" +
            """ {"item": "motion_timer", "value": "off", "valid_values": "[\"off\", \"5\"]"}]"""
        val expected = mapOf(
            ArtLookSetting.Brightness to ArtLookValue(0, 0..10),
            ArtLookSetting.ColourTone to ArtLookValue(3, -5..5),
        )
        assertEquals(expected, parseArtLook(reply("data" to data)))
        assertEquals(emptyMap(), parseArtLook(reply("data" to """[{"item": "brightness", "value": "0"}]""")))
        assertEquals(emptyMap(), parseArtLook(reply()))
    }

    @Test
    fun slideshowNameFollowsTheApiVersion() {
        assertEquals("auto_rotation", slideshowNames("2.03").first())
        assertEquals("slideshow", slideshowNames("4.3.4.0").first())
        assertEquals("slideshow", slideshowNames("6.0.0.0").first())
        assertEquals("slideshow", slideshowNames(null).first())
        assertEquals(2, slideshowNames(null).size)
    }

    @Test
    fun slideshowFieldsSayOffWithoutMinutes() {
        assertEquals(JsonPrimitive("off"), slideshowFields(null, "MY-C0002", shuffle = false)["value"])
        assertEquals(JsonPrimitive("slideshow"), slideshowFields(null, "MY-C0002", shuffle = false)["type"])
        assertEquals(JsonPrimitive("15"), slideshowFields(15, "MY-C0004", shuffle = true)["value"])
        assertEquals(JsonPrimitive("shuffleslideshow"), slideshowFields(15, "MY-C0004", shuffle = true)["type"])
    }

    @Test
    fun d2dFileHeaderNeedsItsFields() {
        val header = parseD2dFileHeader(
            """{"num": 0, "total": 2, "fileLength": 12, "fileType": "jpg", "fileID": "MY_F0001"}""",
        )
        assertEquals(D2dFileHeader("MY_F0001", "jpg", 12, 0, 2), header)
        assertNull(parseD2dFileHeader("""{"num": 0, "total": 2, "fileType": "jpg", "fileID": "MY_F0001"}"""))
    }
}
