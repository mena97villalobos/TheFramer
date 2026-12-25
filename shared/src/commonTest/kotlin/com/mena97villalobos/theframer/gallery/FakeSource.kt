package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlin.test.assertIs

/**
 * A museum's server that answers as [answer] says and keeps every request it got. It answers on the caller's thread:
 * from another one, a test's clock would run on while it waits, and every time limit would be over at once.
 */
internal class FakeSource(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) {
    val requests = mutableListOf<HttpRequestData>()
    val http = HttpClient(MockEngine) {
        engine {
            dispatcher = Dispatchers.Unconfined
            addHandler { request ->
                requests += request
                answer(request)
            }
        }
        configureGalleryClient()
    }

    /** The only request it got. */
    val request: HttpRequestData get() = requests.single()

    constructor(body: String, status: HttpStatusCode = HttpStatusCode.OK) : this({ json(body, status) })
}

internal fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

internal suspend fun ArtCollection.pageOf(query: String = "", page: Int = 0): ArtPage =
    assertIs<GalleryResult.Success<ArtPage>>(page(query, page)).value

internal suspend fun ArtCollection.works(query: String = "", page: Int = 0): List<Artwork> =
    pageOf(query, page).artworks

internal suspend fun ArtCollection.failure(query: String = "", page: Int = 0): GalleryError =
    assertIs<GalleryResult.Failure>(page(query, page)).error

/** A work with nothing to it but its [id] and its shape. */
internal fun work(id: Any, width: Int = 4000, height: Int = 2500, source: ArtSource = ArtSource.Met) = Artwork(
    source = source,
    id = id.toString(),
    title = "Work $id",
    artist = "Artist",
    date = "",
    medium = "",
    dimensions = "",
    imageUrl = "https://example.test/$id.jpg",
    thumbnailUrl = "https://example.test/$id-small.jpg",
    objectUrl = "https://example.test/$id",
    width = width,
    height = height,
)
