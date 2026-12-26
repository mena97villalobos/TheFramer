package com.mena97villalobos.theframer.tv.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the app is connected. */
private const val HOST = "192.168.1.30"

/** Far more than any TV sends. */
private const val NESTED = 1_000

class FrameProtocolTest {
    private val name = encodeClientName()

    @Test
    fun clientNameIsPaddedStandardBase64() {
        assertEquals("VGhlRnJhbWVy", encodeClientName("TheFramer"))
        assertEquals("U2Ftc3VuZ1R2UmVtb3Rl", encodeClientName("SamsungTvRemote"))
        assertEquals("RnJhbWUgQ3JvcA==", encodeClientName("Frame Crop"))
    }

    @Test
    fun productionUrlsAreTlsOn8002AndHttpOn8001() {
        val endpoint = TvEndpoint("192.168.1.20")
        assertEquals(
            "wss://192.168.1.20:8002/api/v2/channels/com.samsung.art-app?name=RnJhbWUgQ3JvcA%3D%3D&token=123",
            endpoint.channelUrl(FrameChannel.ART, "RnJhbWUgQ3JvcA==", "123"),
        )
        assertEquals("http://192.168.1.20:8001/api/v2/", endpoint.deviceInfoUrl())
    }

    @Test
    fun tokenIsLeftOutWhenUnknown() {
        val url = TvEndpoint("10.0.2.2", tls = false).channelUrl(FrameChannel.REMOTE, name, null)
        assertEquals("ws://10.0.2.2:8002/api/v2/channels/samsung.remote.control?name=VGhlRnJhbWVy", url)
    }

    @Test
    fun connectWithIntegerToken() {
        val frame = parseTvFrame("""{"data":{"token":123456789},"event":"ms.channel.connect","from":"host"}""")
        assertEquals(TvFrame.Connected("123456789"), frame)
    }

    @Test
    fun connectWithStringToken() {
        val frame = parseTvFrame(
            """{"data":{"clients":[],"id":"abc","token":"12345678"},"event":"ms.channel.connect","from":"host"}""",
        )
        assertEquals(TvFrame.Connected("12345678"), frame)
    }

    @Test
    fun reconnectTokenOnlyUnderClientAttributes() {
        val text = """{"data":{"clients":[
            {"attributes":{"name":null},"deviceName":"Smart Device","id":"h","isHost":true},
            {"attributes":{"name":"other","token":"999"},"deviceName":"other","id":"o","isHost":false},
            {"attributes":{"name":"$name","token":"11112222"},"deviceName":"$name","id":"u","isHost":false}
            ],"id":"x"},"event":"ms.channel.connect","from":"host"}"""
        assertEquals(TvFrame.Connected("11112222"), parseTvFrame(text))
    }

    @Test
    fun ourEntryIsAlsoKnownByTheIdOfTheConnection() {
        val text = """{"data":{"clients":[
            {"attributes":{"name":"other","token":"999"},"id":"o","isHost":false},
            {"attributes":{"token":"11112222"},"id":"x","isHost":false}
            ],"id":"x"},"event":"ms.channel.connect"}"""
        assertEquals(TvFrame.Connected("11112222"), parseTvFrame(text))
    }

    @Test
    fun anotherDevicesTokenIsNotOurs() {
        val text = """{"data":{"clients":[{"attributes":{"name":"other","token":"999"},"id":"o","isHost":false}],
            "id":"x"},"event":"ms.channel.connect"}"""
        assertEquals(TvFrame.Connected(token = null, strayToken = "999"), parseTvFrame(text))
    }

    @Test
    fun connectWithoutAnyTokenGivesNull() {
        assertEquals(TvFrame.Connected(null), parseTvFrame("""{"event":"ms.channel.connect","data":{"id":"x"}}"""))
    }

    @Test
    fun channelEvents() {
        assertEquals(TvFrame.Ready, parseTvFrame("""{"data":{},"event":"ms.channel.ready"}"""))
        assertEquals(TvFrame.ChannelTimeOut, parseTvFrame("""{"event":"ms.channel.timeOut"}""" + "\n"))
        assertEquals(TvFrame.Unauthorized, parseTvFrame("""{"event":"ms.channel.unauthorized","from":"host"}"""))
        assertEquals(
            TvFrame.Other("ms.channel.clientConnect"),
            parseTvFrame("""{"event":"ms.channel.clientConnect"}"""),
        )
        assertNull(parseTvFrame("not json"))
    }

    @Test
    fun d2dMessageIsDecodedTwiceAndCorrelatedOnRequestIdThenId() {
        val modern = d2d("""{"event":"get_artmode_status","request_id":"r1","value":"off"}""")
        assertEquals("r1", modern.correlationId)
        assertEquals("off", modern.string("value"))
        val old = d2d("""{"id":"i1","event":"artmode_status","value":"off","target_client_id":"t"}""")
        assertEquals("i1", old.correlationId)
        assertNull(d2d("""{"event":"image_added","content_id":"MY_F0049"}""").correlationId)
    }

    @Test
    fun errorCodeIsAString() {
        val reply = d2d("""{"id":"u","event":"error","request_data":"{}","error_code":"-1","target_client_id":"t"}""")
        assertEquals("-1", reply.errorCode)
        assertNull(d2d("""{"event":"api_version","request_id":"u","version":"4.3.4.0"}""").errorCode)
    }

    @Test
    fun requestEnvelopeCarriesTheInnerRequestAsAString() {
        val frame = Json.parseToJsonElement(artRequest("get_artmode_status", "U").toFrame()).jsonObject
        assertEquals("ms.channel.emit", frame["method"]?.jsonPrimitive?.content)
        val params = frame["params"]!!.jsonObject
        assertEquals("art_app_request", params["event"]?.jsonPrimitive?.content)
        assertEquals("host", params["to"]?.jsonPrimitive?.content)
        val data = params["data"]!!.jsonPrimitive
        assertTrue(data.isString)
        val inner = Json.parseToJsonElement(data.content).jsonObject
        assertEquals("get_artmode_status", inner["request"]?.jsonPrimitive?.content)
        assertEquals("U", inner["id"]?.jsonPrimitive?.content)
        assertEquals("U", inner["request_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun sendImageRequestFields() {
        val inner = sendImageRequest("U", 2_000_000, "2026:01:02 03:04:05", 12_345_678).inner
        assertEquals("send_image", inner.text("request"))
        assertEquals("jpg", inner.text("file_type"))
        assertEquals(2_000_000, inner["file_size"]!!.jsonPrimitive.long)
        assertFalse(inner["file_size"]!!.jsonPrimitive.isString)
        assertEquals("2026:01:02 03:04:05", inner.text("image_date"))
        assertEquals("none", inner.text("matte_id"))
        assertEquals("none", inner.text("portrait_matte_id"))
        val connInfo = assertIs<JsonObject>(inner["conn_info"])
        assertEquals("socket", connInfo.text("d2d_mode"))
        assertEquals(12_345_678, connInfo["connection_id"]!!.jsonPrimitive.long)
        assertEquals("U", connInfo.text("id"))
    }

    @Test
    fun selectImageSendsNullCategoryAndBooleanShow() {
        val inner = selectImageRequest("S", "MY_F0049").inner
        assertEquals("MY_F0049", inner.text("content_id"))
        assertEquals(JsonNull, inner["category_id"])
        assertEquals(JsonPrimitive(true), inner["show"])
        assertEquals("S", inner.text("request_id"))
    }

    @Test
    fun readyToUseConnInfoIsANestedJsonString() {
        val reply = d2d(
            """{"request_id":"U","event":"ready_to_use","conn_info":"{\"contentInfo\":\"{\\\"d2d_mode\\\":""" +
                """\\\"socket\\\",\\\"connection_id\\\":\\\"\\\",\\\"id\\\":\\\"U\\\",\\\"ConnectData\\\":null}\",""" +
                """\"event\":\"get_d2d_connection\",\"ip\":\"192.168.1.9\",\"port\":\"40001\",\"key\":\"k3yk3yk3\",""" +
                """\"stat\":\"ok\",\"mode\":\"socket\",\"secured\":true}"}""",
        )
        assertEquals(D2dConnection(HOST, 40_001, "k3yk3yk3", secured = true), parseConnInfo(reply, HOST))
    }

    @Test
    fun connInfoAsObjectWithoutSecuredIsPlain() {
        val reply = d2d("""{"id":"U","event":"ready_to_use","conn_info":{"ip":"10.0.0.5","port":"40000","key":"k"}}""")
        assertEquals(D2dConnection(HOST, 40_000, "k", secured = false), parseConnInfo(reply, HOST))
    }

    @Test
    fun theTransferGoesToTheTvWhateverAddressTheReplyNames() {
        listOf("203.0.113.7", "example.org", "127.0.0.1", "").forEach { named ->
            val reply = d2d("""{"id":"U","conn_info":{"ip":"$named","port":"40000","key":"k"}}""")
            assertEquals(HOST, parseConnInfo(reply, HOST)?.ip, named)
        }
    }

    @Test
    fun aPortThatDoesNotExistIsNoConnection() {
        listOf("0", "-1", "65536", "x").forEach { port ->
            assertNull(parseConnInfo(d2d("""{"id":"U","conn_info":{"port":"$port","key":"k"}}"""), HOST), port)
        }
    }

    @Test
    fun anObjectWhereATextBelongsIsLeftOut() {
        val info = parseDeviceInfo("""{"device":{"name":{"a":[1]},"model":[],"id":"uuid:abc"}}""")
        assertEquals("uuid:abc", info?.id)
        assertNull(info?.name)
        assertNull(info?.model)
    }

    @Test
    fun aReplyNestedWithoutEndIsNoReply() {
        val nested = """{"a":""".repeat(NESTED) + "1" + "}".repeat(NESTED)
        assertNull(parseDeviceInfo("""{"device":$nested}"""))
        assertNull(parseTvFrame(nested))
    }

    @Test
    fun d2dHeaderIsBigEndianLengthThenJson() {
        val header = d2dHeader(fileLength = 1234, secKey = "k3yk3yk3")
        val length = (header[0].toInt() and 0xFF shl 24) or (header[1].toInt() and 0xFF shl 16) or
            (header[2].toInt() and 0xFF shl 8) or (header[3].toInt() and 0xFF)
        assertEquals(header.size - 4, length)
        val json = Json.parseToJsonElement(header.copyOfRange(4, header.size).decodeToString()).jsonObject
        assertEquals(0, json["num"]!!.jsonPrimitive.long.toInt())
        assertEquals(1, json["total"]!!.jsonPrimitive.long.toInt())
        assertEquals(1234, json["fileLength"]!!.jsonPrimitive.long)
        assertEquals("jpg", json.text("fileType"))
        assertEquals("k3yk3yk3", json.text("secKey"))
        assertEquals("0.0.1", json.text("version"))
        assertContentEquals(byteArrayOf(0, 0, 0), header.copyOfRange(0, 3))
    }

    @Test
    fun deviceInfoWithIsSupportAsStringOrObject() {
        val asString = """{"device":{"FrameTVSupport":"true","TokenAuthSupport":"true","PowerState":"on",
            "model":"22_PONTUSM_FTV","modelName":"QN43LS03B","name":"[TV] Samsung Frame (43)",
            "id":"uuid:abc"},"isSupport":"{\"DMP_available\":\"true\"}","remote":"1.0","version":"2.0.25"}"""
        val info = parseDeviceInfo(asString)!!
        assertEquals("[TV] Samsung Frame (43)", info.name)
        assertEquals("22_PONTUSM_FTV", info.model)
        assertEquals("QN43LS03B", info.modelName)
        assertTrue(info.frameTvSupport)
        assertTrue(info.tokenAuthSupport)
        assertEquals("uuid:abc", info.id)

        val asObject = """{"device":{"FrameTVSupport":"false","TokenAuthSupport":"true","PowerState":"standby",
            "model":"25_PTM_FTV","name":"Frame"},"isSupport":{"DMP_available":"true"}}"""
        val info2025 = parseDeviceInfo(asObject)!!
        assertFalse(info2025.frameTvSupport)
        assertEquals("standby", info2025.powerState)
        assertNull(parseDeviceInfo("""{"no":"device"}"""))
    }

    private fun d2d(inner: String): ArtReply {
        val outer = """{"event":"d2d_service_message","from":"f","data":${Json.encodeToString(inner)}}"""
        return assertIs<TvFrame.ArtMessage>(parseTvFrame(outer)).message
    }

    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.content
}
