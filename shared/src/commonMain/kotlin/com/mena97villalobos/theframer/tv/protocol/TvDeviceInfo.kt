package com.mena97villalobos.theframer.tv.protocol

/** What the REST `/api/v2/` endpoint says about the TV. All values are strings on the wire. */
internal data class TvDeviceInfo(
    val id: String?,
    val name: String?,
    val model: String?,
    val modelName: String?,
    val frameTvSupport: Boolean,
    val tokenAuthSupport: Boolean,
    val powerState: String?,
)

/** Parses the REST device info, or null when the body has no `device` object. */
internal fun parseDeviceInfo(body: String): TvDeviceInfo? {
    val root = parseObjectOrNull(body)
    val device = root?.get("device").decodeNestedObject()
    return if (root == null || device == null) {
        null
    } else {
        TvDeviceInfo(
            id = device.string("id") ?: device.string("duid") ?: root.string("id"),
            name = (device.string("name") ?: root.string("name"))?.let(::decodeHtmlQuotes),
            model = device.string("model"),
            modelName = device.string("modelName"),
            frameTvSupport = device.string("FrameTVSupport").equals("true", ignoreCase = true),
            tokenAuthSupport = device.string("TokenAuthSupport").equals("true", ignoreCase = true),
            powerState = device.string("PowerState"),
        )
    }
}

private fun decodeHtmlQuotes(value: String): String = value.replace("&quot;", "\"").replace("&#34;", "\"")
