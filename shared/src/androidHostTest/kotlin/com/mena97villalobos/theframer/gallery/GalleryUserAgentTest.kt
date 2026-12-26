package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val APP = "TheFramer/dev (https://github.com/mena97villalobos/TheFramer)"

class GalleryUserAgentTest {
    private val sent = mutableListOf<String?>()
    private val http = HttpClient(
        MockEngine { request ->
            sent += request.headers[HttpHeaders.UserAgent]
            respond("{}")
        },
    ) { configureGalleryClient() }

    @Test
    fun theGalleryClientSendsOkHttpsUserAgentNotKtors() = runTest {
        http.get("https://www.artic.edu/iiif/2/x/full/400,/0/default.jpg")

        assertEquals(galleryUserAgent, sent.single())
        assertTrue(galleryUserAgent.startsWith("okhttp/"), galleryUserAgent)
    }

    @Test
    fun wikimediaGetsTheApplicationsNameFirst() = runTest {
        http.get("https://commons.wikimedia.org/w/api.php")
        http.get("https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/X.jpg/500px-X.jpg")

        assertEquals(List<String?>(2) { "$APP $galleryUserAgent" }, sent.toList())
    }

    @Test
    fun onlyWikimediasOwnHostsCountAsWikimedia() {
        assertEquals("$APP $galleryUserAgent", galleryUserAgentFor("wikimedia.org"))
        assertEquals(galleryUserAgent, galleryUserAgentFor("evil-wikimedia.org"))
        assertEquals(galleryUserAgent, galleryUserAgentFor("wikimedia.org.example.test"))
    }
}
