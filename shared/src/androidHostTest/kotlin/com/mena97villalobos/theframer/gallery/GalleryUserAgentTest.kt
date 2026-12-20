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

class GalleryUserAgentTest {
    @Test
    fun theGalleryClientSendsOkHttpsUserAgentNotKtors() = runTest {
        var sent: String? = null
        val http = HttpClient(
            MockEngine { request ->
                sent = request.headers[HttpHeaders.UserAgent]
                respond("{}")
            },
        ) { configureGalleryClient() }

        http.get("https://www.artic.edu/iiif/2/x/full/400,/0/default.jpg")

        assertEquals(galleryUserAgent, sent)
        assertTrue(galleryUserAgent.startsWith("okhttp/"), galleryUserAgent)
    }
}
