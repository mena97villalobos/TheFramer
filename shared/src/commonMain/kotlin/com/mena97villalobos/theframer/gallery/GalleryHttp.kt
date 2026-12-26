package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder

private const val REQUEST_TIMEOUT_MS = 15_000L
private const val CONNECT_TIMEOUT_MS = 8_000L

/** How long a picture's download may stand still. A whole one has no limit: some originals are tens of megabytes. */
private const val STALLED_DOWNLOAD_MS = 20_000L

/** Tries after the first, with a pause before each. */
private const val DOWNLOAD_RETRIES = 2
private const val RETRY_PAUSE_MS = 1_000L

/**
 * The User-Agent of gallery requests, image downloads included, wherever [galleryUserAgentFor] does not say otherwise:
 * the HTTP library's own, "okhttp/<version>" on Android. The Art Institute of Chicago's image server answers Ktor's
 * default ("Ktor client"), curl's and a browser's with a Cloudflare challenge page instead of the image (seen on
 * 2026-12-20), and lets OkHttp's through.
 */
internal expect val galleryUserAgent: String

private const val WIKIMEDIA = "wikimedia.org"

/** The app as Wikimedia's User-Agent policy asks for it: its name and version, and where its maintainer is reached. */
private val appUserAgent: String get() = "TheFramer/$appVersion (https://github.com/mena97villalobos/TheFramer)"

/** The User-Agent [host] gets. Wikimedia refuses an HTTP library's bare name and wants the application's before it. */
internal fun galleryUserAgentFor(host: String): String {
    val isWikimedia = host == WIKIMEDIA || host.endsWith(".$WIKIMEDIA")
    return if (isWikimedia) "$appUserAgent $galleryUserAgent" else galleryUserAgent
}

/** Sends each host the User-Agent it accepts, for every client that asks a source for data or for a picture. */
internal val GalleryUserAgent = createClientPlugin("GalleryUserAgent") {
    onRequest { request, _ -> request.headers[HttpHeaders.UserAgent] = galleryUserAgentFor(request.url.host) }
}

/**
 * Refuses an address that is not https. Addresses of pictures come out of the sources' answers, and the app may use
 * plain http because the TV needs it, so without this an answer could make the phone ask any device on its network.
 */
internal val HttpsOnly = createClientPlugin("HttpsOnly") {
    onRequest { request, _ ->
        if (request.url.protocol != URLProtocol.HTTPS) throw GalleryFailure(GalleryError.Malformed)
    }
}

/** The one engine under [galleryHttp] and [galleryImageHttp], so that they share their connections. */
internal expect fun createGalleryEngine(): HttpClientEngine

private val sharedEngine by lazy { createGalleryEngine() }

/** What the sources' data is asked with, for the whole process. */
internal val galleryHttp: HttpClient by lazy { HttpClient(sharedEngine) { configureGalleryClient() } }

/** What pictures are loaded with, for the whole process. */
internal val galleryImageHttp: HttpClient by lazy { HttpClient(sharedEngine) { configureImageClient() } }

/** Reads what the sources send: fields nobody asked for are ignored, and a null becomes the field's default. */
internal val galleryJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

internal fun HttpClientConfig<*>.configureGalleryClient() {
    install(HttpsOnly)
    install(GalleryUserAgent)
    install(ContentNegotiation) { json(galleryJson) }
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
    }
}

/**
 * For pictures: no limit on a download that keeps coming, and another try when the server is silent or fails. Some
 * image servers draw a size nobody asked for lately first: Wellcome's takes up to a minute, and answers at once the
 * next time (seen on 2026-12-25).
 */
internal fun HttpClientConfig<*>.configureImageClient() {
    install(HttpsOnly)
    install(GalleryUserAgent)
    install(HttpRequestRetry) {
        retryOnServerErrors(DOWNLOAD_RETRIES)
        retryOnExceptionIf(DOWNLOAD_RETRIES) { _, cause -> cause is SocketTimeoutException }
        constantDelay(RETRY_PAUSE_MS, randomizationMs = 0)
    }
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
        socketTimeoutMillis = STALLED_DOWNLOAD_MS
    }
}

/** The JSON at [url] as a [T]; see [bodyAsJson]. */
internal suspend inline fun <reified T> HttpClient.getJson(url: String, block: HttpRequestBuilder.() -> Unit = {}): T =
    get(url, block).bodyAsJson()

/** This answer's body as a [T], whatever content type it comes with: some archives call their JSON plain text. */
internal suspend inline fun <reified T> HttpResponse.bodyAsJson(): T {
    requireGallerySuccess()
    return galleryJson.decodeFromString(bodyAsText())
}

/** A refusal (403, 429) means the source was asked too often: The Met answers 403 after some 80 quick requests. */
internal fun HttpResponse.requireGallerySuccess() {
    if (status.isSuccess()) return
    val refused = status == HttpStatusCode.Forbidden || status == HttpStatusCode.TooManyRequests
    throw GalleryFailure(if (refused) GalleryError.Busy else GalleryError.Server)
}

/**
 * A list that leaves out the records it cannot read, so that one odd record does not cost the page. When it can read
 * none of them the answer is malformed: that is not the same as nothing found.
 */
internal class ReadableRecords<T>(private val record: KSerializer<T>) : KSerializer<List<T>> {
    private val list = ListSerializer(record)
    override val descriptor: SerialDescriptor = list.descriptor

    override fun deserialize(decoder: Decoder): List<T> {
        val input = decoder as JsonDecoder
        val records = input.decodeJsonElement() as? JsonArray ?: throw SerializationException("This is not a list.")
        val readable = records.mapNotNull {
            runCatching { input.json.decodeFromJsonElement(record, it) }.getOrNull()
        }
        if (readable.isEmpty() && records.isNotEmpty()) throw SerializationException("None of the records can be read.")
        return readable
    }

    override fun serialize(encoder: Encoder, value: List<T>) = list.serialize(encoder, value)
}
