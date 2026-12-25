package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val IIIF = "https://iip.smk.dk/iiif/jp2/KMS1.tif.jp2"

private fun smkItem(
    number: String = "KMS1",
    publicDomain: Boolean = true,
    iiif: String = IIIF,
    native: String = "https://api.smk.dk/native/$number.jpg",
) = """
    {"object_number":"$number","public_domain":$publicDomain,"has_image":true,
     "titles":[{"title":"Et landskab","language":"dansk"}],
     "production":[{"creator":"Eckersberg, C.W.","creator_forename":"C.W.","creator_surname":"Eckersberg"}],
     "production_date":[{"period":"1830-1835","start":"1830-01-01T00:00:00.000Z"}],
     "image_thumbnail":"https://iip.smk.dk/thumb/$number.jpg","image_native":"$native",
     "image_iiif_id":"$iiif","image_width":3000,"image_height":2000,
     "frontend_url":"https://open.smk.dk/artwork/image/$number",
     "techniques":["olie"],"materials":["lærred"],
     "dimensions":[{"type":"height","value":"54","unit":"cm"},{"type":"width","value":81,"unit":"cm"}],
     "unknown":{"x":1}}
""".trimIndent()

private fun answer(vararg items: String, found: Int = items.size) =
    """{"offset":0,"rows":20,"found":$found,"items":[${items.joinToString(",")}]}"""

private suspend fun found(vararg items: String): List<Artwork> = SmkClient(FakeSource(answer(*items)).http).works("hav")

class SmkClientTest {
    @Test
    fun mapsAnItemToAnArtwork() = runTest {
        val artwork = found(smkItem()).single()

        assertEquals(ArtSource.Smk, artwork.source)
        assertEquals("KMS1", artwork.id)
        assertEquals("Et landskab", artwork.title)
        assertEquals("Eckersberg, C.W.", artwork.artist)
        assertEquals("1830-1835", artwork.date)
        assertEquals("olie, lærred", artwork.medium)
        assertEquals("height 54 cm, width 81 cm", artwork.dimensions)
        assertEquals("$IIIF/full/!3840,3840/0/default.jpg", artwork.imageUrl)
        assertEquals("https://iip.smk.dk/thumb/KMS1.jpg", artwork.thumbnailUrl)
        assertEquals("https://open.smk.dk/artwork/image/KMS1", artwork.objectUrl)
    }

    @Test
    fun fallsBackToTheNativeImageWithoutAnIiifId() = runTest {
        assertEquals("https://api.smk.dk/native/KMS1.jpg", found(smkItem(iiif = "")).single().imageUrl)
    }

    @Test
    fun itemsThatAreNotPublicDomainOrHaveNoImageAreDropped() = runTest {
        val items = found(smkItem("A", publicDomain = false), smkItem("B", iiif = "", native = ""), smkItem("C"))

        assertEquals(listOf("C"), items.map { it.id })
    }

    @Test
    fun theSearchTermCannotInjectFiltersOrOperators() = runTest {
        val source = FakeSource(answer())

        SmkClient(source.http).works("  sol],[public_domain:false AND \"x\" OR NOT ")

        assertEquals("/api/v1/art/search/", source.request.url.encodedPath)
        val sent = source.request.url.parameters
        assertEquals("sol public domain false x", sent["keys"])
        assertEquals("[has_image:true],[public_domain:true],[object_names:maleri]", sent["filters"])
        assertEquals("20", sent["rows"])
        assertEquals("en", sent["lang"])
    }

    @Test
    fun aSearchWithoutALetterAsksNothing() = runTest {
        val source = FakeSource(answer(smkItem()))

        assertEquals(emptyList(), SmkClient(source.http).works("[]\""))
        assertTrue(source.requests.isEmpty())
    }

    @Test
    fun theFeaturedSetIsASearchPageAfterPage() = runTest {
        val source = FakeSource { request ->
            val offset = request.url.parameters["offset"]!!.toInt()
            json(answer(*Array(20) { smkItem("KMS${offset + it}") }, found = 40))
        }
        val client = SmkClient(source.http)

        assertEquals("KMS20", client.works(page = 1).first().id)
        assertEquals(false, client.pageOf(page = 1).hasMore)
        assertEquals(setOf<String?>("landskab"), source.requests.map { it.url.parameters["keys"] }.toSet())
    }
}
