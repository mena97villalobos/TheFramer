package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

private const val REQUEST_TIMEOUT_MS = 15_000L
private const val CONNECT_TIMEOUT_MS = 8_000L

/**
 * The User-Agent of gallery requests, image downloads included, wherever [galleryUserAgentFor] does not say otherwise:
 * the HTTP library's own, "okhttp/<version>" on Android. The Art Institute of Chicago's image server answers Ktor's
 * default ("Ktor client"), curl's and a browser's with a Cloudflare challenge page instead of the image (seen on
 * 2026-12-20), and lets OkHttp's through.
 */
internal expect val galleryUserAgent: String

private const val WIKIMEDIA = "wikimedia.org"

/** The User-Agent [host] gets. Wikimedia refuses an HTTP library's bare name and wants the application's before it. */
internal fun galleryUserAgentFor(host: String): String {
    val isWikimedia = host == WIKIMEDIA || host.endsWith(".$WIKIMEDIA")
    return if (isWikimedia) "art-gallery-android/1.0 $galleryUserAgent" else galleryUserAgent
}

/** Sends each host the User-Agent it accepts, for every client that asks a source for data or for a picture. */
internal val GalleryUserAgent = createClientPlugin("GalleryUserAgent") {
    onRequest { request, _ -> request.headers[HttpHeaders.UserAgent] = galleryUserAgentFor(request.url.host) }
}

/** The one HTTP client every museum shares: JSON, with timeouts and [GalleryUserAgent], on the default engine. */
fun createGalleryHttpClient(): HttpClient = HttpClient { configureGalleryClient() }

internal fun HttpClientConfig<*>.configureGalleryClient() {
    install(GalleryUserAgent)
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
    }
}
