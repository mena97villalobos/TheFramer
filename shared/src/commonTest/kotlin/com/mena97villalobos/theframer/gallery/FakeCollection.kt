package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.delay

/**
 * A source that answers page n with the n-th of [pages] after [takes] milliseconds, and says there is more until the
 * last one. [asked] keeps every page it was asked for.
 */
internal class FakeCollection(
    override val source: ArtSource,
    private val pages: List<GalleryResult<ArtPage>>,
    private val takes: Long = 0,
    override val quick: Boolean = true,
) : ArtCollection {
    val asked = mutableListOf<Int>()
    var running = 0
        private set
    var answer: (Int) -> GalleryResult<ArtPage> = { page -> pages[page] }

    override suspend fun page(query: String, page: Int): GalleryResult<ArtPage> {
        asked += page
        running++
        try {
            delay(takes)
        } finally {
            running--
        }
        return answer(page)
    }

    override suspend fun featured(): GalleryResult<List<Artwork>> = error("The gallery asks for pages.")

    override suspend fun search(query: String): GalleryResult<List<Artwork>> = error("The gallery asks for pages.")
}

/** Works "<source>1", "<source>2" and so on, by their numbers. */
internal fun works(source: ArtSource, numbers: IntRange): List<Artwork> =
    numbers.map { testArtwork("$source$it", source) }

internal fun pageOf(source: ArtSource, numbers: IntRange, hasMore: Boolean = false, failed: Int = 0) =
    GalleryResult.Success(ArtPage(works(source, numbers), hasMore, failed))

internal fun testArtwork(id: String, source: ArtSource = ArtSource.Met, title: String = "Work $id") = Artwork(
    source = source,
    id = id,
    title = title,
    artist = "Artist",
    date = "1889",
    medium = "Oil on canvas",
    dimensions = "",
    imageUrl = "https://example.test/$id.jpg",
    thumbnailUrl = "https://example.test/$id-small.jpg",
    objectUrl = "https://example.test/$id",
    width = 4000,
    height = 2500,
)
