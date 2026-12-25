package com.mena97villalobos.theframer.gallery

import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val PDM = "http://creativecommons.org/publicdomain/mark/1.0/"
private const val IN_COPYRIGHT = "http://rightsstatements.org/vocab/InC/1.0/"
private const val PREF_LABEL = "http://www.w3.org/2004/02/skos/core#prefLabel"

/** Trimmed from the live `edm-framed` record of The Milkmaid (200108369) on 2026-12-19. */
private val milkmaidJson = """
    {"@context":"https://www.europeana.eu/schemas/context/edm.jsonld",
     "id":"https://id.rijksmuseum.nl/200108369#aggregation","type":"Aggregation",
     "aggregatedCHO":{
       "id":"https://id.rijksmuseum.nl/200108369","type":"ProvidedCHO",
       "alternative":{"nl":["De keukenmeid","De melkmeid"]},
       "created":[{"@language":"en","@value":"c. 1660"},{"@language":"nl","@value":"ca. 1660"}],
       "creator":[{"id":"https://id.rijksmuseum.nl/2101778","type":"edm:Agent",
         "$PREF_LABEL":[{"@language":"en","@value":"Johannes Vermeer"},
           {"@language":"nl","@value":"Johannes Vermeer"}]}],
       "dcType":[{"id":"https://id.rijksmuseum.nl/2208",
         "$PREF_LABEL":[{"@language":"en","@value":"painting"},{"@language":"nl","@value":"schilderij"}]}],
       "extent":[{"@language":"en","@value":"height 45.5 cm x width 41 cm"},
         {"@language":"nl","@value":"hoogte 45,5 cm x breedte 41 cm"}],
       "identifier":["SK-A-2344"],
       "medium":[
         {"id":"https://id.rijksmuseum.nl/22010",
          "$PREF_LABEL":[{"@language":"en","@value":"canvas"},{"@language":"nl","@value":"doek"}]},
         {"id":"https://id.rijksmuseum.nl/2209",
          "$PREF_LABEL":[{"@language":"en","@value":"oil paint (paint)"},{"@language":"nl","@value":"olieverf"}]}],
       "title":{"en":"The Milkmaid","nl":"Het melkmeisje"}},
     "edmRights":"$PDM",
     "isShownAt":{"id":"https://www.rijksmuseum.nl/nl/collectie/object/SK-A-2344--42dd0e658c2979aec8e144d2357c55c0"},
     "isShownBy":{"id":"https://iiif.micr.io/QkOGy/full/max/0/default.jpg","type":"WebResource"}}
""".trimIndent()

/** A record in the shape the live API gives: a language-map title, one creator, an IIIF image. */
private fun recordJson(
    id: Long,
    rights: String = PDM,
    image: String? = "https://iiif.micr.io/img$id/full/max/0/default.jpg",
    title: String = """{"en":"Painting $id","nl":"Schilderij $id"}""",
    identifier: String? = "SK-A-$id",
): String {
    val identifierField = identifier?.let { """"identifier":"$it",""" }.orEmpty()
    val imageField = image?.let { """"isShownBy":{"id":"$it"},""" }.orEmpty()
    return """
        {"aggregatedCHO":{
           "title":$title,
           "creator":{"id":"https://id.rijksmuseum.nl/1","$PREF_LABEL":{"@language":"en","@value":"Artist $id"}},
           "created":{"@language":"en","@value":"1650"},
           $identifierField
           "unknownField":"ignored"},
         $imageField
         "isShownAt":{"id":"https://www.rijksmuseum.nl/nl/collectie/object/$id"},
         "edmRights":"$rights"}
    """.trimIndent()
}

private fun searchItem(id: Long) = """{"id":"https://id.rijksmuseum.nl/$id","type":"HumanMadeObject"}"""

private fun searchJson(ids: List<Long>) = """
    {"@context":"https://linked.art/ns/v1/search.json","type":"OrderedCollectionPage",
     "partOf":{"type":"OrderedCollection","totalItems":${ids.size}},
     "orderedItems":[${ids.joinToString(",") { searchItem(it) }}]}
""".trimIndent()

private val HttpRequestData.isSearch: Boolean get() = url.encodedPath == "/search/collection"

private val HttpRequestData.number: Long get() = url.encodedPath.substringAfterLast('/').toLong()

/** The Rijksmuseum, whose searches find [byTitle] and [byCreator] and whose records are what [record] says. */
private fun rijksmuseum(
    byTitle: List<Long>,
    byCreator: List<Long> = emptyList(),
    record: (Long) -> String = ::recordJson,
) = FakeSource { request ->
    val body = when {
        !request.isSearch -> record(request.number)
        "title" in request.url.parameters -> searchJson(byTitle)
        else -> searchJson(byCreator)
    }
    respond(body, headers = headersOf(HttpHeaders.ContentType, "application/ld+json"))
}

private suspend fun oneWork(record: String): Artwork? =
    RijksmuseumClient(rijksmuseum(listOf(7)) { record }.http).works("x").singleOrNull()

class RijksmuseumClientTest {
    @Test
    fun mapsTheMilkmaidRecordToAnArtwork() = runTest {
        val source = rijksmuseum(listOf(200108369)) { milkmaidJson }

        val artwork = RijksmuseumClient(source.http).works("milkmaid").single()

        assertEquals(ArtSource.Rijksmuseum, artwork.source)
        assertEquals("200108369", artwork.id)
        assertEquals("The Milkmaid", artwork.title)
        assertEquals("Johannes Vermeer", artwork.artist)
        assertEquals("c. 1660", artwork.date)
        assertEquals("canvas, oil paint (paint)", artwork.medium)
        assertEquals("height 45.5 cm x width 41 cm", artwork.dimensions)
        assertEquals("https://iiif.micr.io/QkOGy/full/!3840,3840/0/default.jpg", artwork.imageUrl)
        assertEquals("https://iiif.micr.io/QkOGy/full/!600,1200/0/default.jpg", artwork.thumbnailUrl)
        assertEquals("https://iiif.micr.io/QkOGy/full/!1200,2400/0/default.jpg", artwork.previewUrl)
        assertEquals("https://www.rijksmuseum.nl/en/collection/SK-A-2344", artwork.objectUrl)
        assertEquals("Rijksmuseum, Amsterdam", artwork.credit().source)
    }

    @Test
    fun asksForTheEdmFramedProfileAsLinkedDataJson() = runTest {
        val source = rijksmuseum(listOf(200108369)) { milkmaidJson }

        RijksmuseumClient(source.http).works("milkmaid")

        val sent = source.requests.single { !it.isSearch }
        assertEquals("https://data.rijksmuseum.nl/200108369?_profile=edm-framed", sent.url.toString())
        assertTrue("application/ld+json" in sent.headers[HttpHeaders.Accept].orEmpty(), sent.headers.toString())
    }

    @Test
    fun fallsBackToTheDutchTitleAndTheShownAtPage() = runTest {
        val artwork = oneWork(recordJson(7, title = """{"nl":"Kinderen  van Lingadjati"}""", identifier = null))!!

        assertEquals("Kinderen van Lingadjati", artwork.title)
        assertEquals("Artist 7", artwork.artist)
        assertEquals("", artwork.medium)
        assertEquals("", artwork.dimensions)
        assertEquals("https://www.rijksmuseum.nl/nl/collectie/object/7", artwork.objectUrl)
    }

    @Test
    fun aNonIiifImageIsUsedAsItIs() = runTest {
        val artwork = oneWork(recordJson(7, image = "https://example.org/painting.jpg"))!!

        assertEquals("https://example.org/painting.jpg", artwork.imageUrl)
        assertEquals("https://example.org/painting.jpg", artwork.thumbnailUrl)
    }

    @Test
    fun onlyPublicDomainWorksWithAnImageAreKept() = runTest {
        assertEquals("7", oneWork(recordJson(7, rights = "https://creativecommons.org/publicdomain/zero/1.0/"))?.id)
        assertEquals(null, oneWork(recordJson(7, rights = IN_COPYRIGHT)))
        assertEquals(null, oneWork(recordJson(7, image = null)))
    }

    @Test
    fun aWorkThatIsGoneIsLeftOut() = runTest {
        val source = FakeSource { request ->
            when {
                request.isSearch -> json(searchJson(listOf(1, 2)))
                request.number == 1L -> json("""{"error":"not found"}""", HttpStatusCode.NotFound)
                else -> json(recordJson(2))
            }
        }

        val page = RijksmuseumClient(source.http).pageOf("x")

        assertEquals(listOf("2"), page.artworks.map { it.id })
        assertEquals(0, page.failed)
    }

    @Test
    fun searchAsksForPaintingsWithImagesByTitleAndByCreator() = runTest {
        val source = rijksmuseum(emptyList())

        RijksmuseumClient(source.http).works("  night watch  ")

        val sent = source.requests.map { it.url.parameters }
        assertEquals(
            setOf("night watch" to null, null to "night watch"),
            sent.map { it["title"] to it["creator"] }.toSet(),
        )
        assertTrue(sent.all { it["type"] == "painting" && it["imageAvailable"] == "true" }, sent.toString())
    }

    @Test
    fun printsAreSearchedAsPrintsAndNameTheirTechnique() = runTest {
        // Both fields trimmed from the live record of Hiroshige's Evening Snow at Kanbara on 2026-12-25.
        val technique = """"http://www.europeanafashion.eu/edmfp/technique":[{"id":"https://id.rijksmuseum.nl/2202319",
            "$PREF_LABEL":[{"@language":"en","@value":"color woodcut"},{"@language":"nl","@value":"kleurenhoutsnede"}]}]"""
        val medium = """"medium":[{"id":"https://id.rijksmuseum.nl/22020",
            "$PREF_LABEL":[{"@language":"en","@value":"paper"}]}]"""
        val source = rijksmuseum(listOf(200134811)) { number ->
            recordJson(number).replace(""""unknownField":"ignored"""", "$technique,$medium")
        }

        val artwork = RijksmuseumClient(source.http, RijksmuseumScope.Prints).works("kanbara").single()

        assertEquals(ArtSource.RijksmuseumPrints, artwork.source)
        assertEquals("color woodcut", artwork.medium)
        assertTrue(source.requests.filter { it.isSearch }.all { it.url.parameters["type"] == "print" })
    }

    @Test
    fun titleAndCreatorHitsTakeTurnsWithoutRepeats() = runTest {
        val source = rijksmuseum(byTitle = listOf(1, 2, 3), byCreator = listOf(2, 4, 5))

        assertEquals(listOf("1", "2", "4", "3", "5"), RijksmuseumClient(source.http).works("vermeer").map { it.id })
    }

    @Test
    fun oneSearchServesTheNextPagesToo() = runTest {
        val source = rijksmuseum(byTitle = (1L..30L).toList())
        val client = RijksmuseumClient(source.http)

        assertEquals((13..24).map { "$it" }, client.works("landscape", page = 1).map { it.id })
        assertEquals(2, source.requests.count { it.isSearch })
    }

    @Test
    fun oneSideOfTheSearchIsEnough() = runTest {
        val source = FakeSource { request ->
            when {
                !request.isSearch -> json(recordJson(request.number))
                "title" in request.url.parameters -> json("", HttpStatusCode.BadGateway)
                else -> json(searchJson(listOf(6)))
            }
        }

        assertEquals(listOf("6"), RijksmuseumClient(source.http).works("rembrandt").map { it.id })
        assertEquals(GalleryError.Server, RijksmuseumClient(FakeSource("", HttpStatusCode.Gone).http).failure("monet"))
    }

    @Test
    fun theFeaturedPaintingsComeWithTheApp() = runTest {
        val source = rijksmuseum(emptyList())

        assertEquals(RijksmuseumCuratedArtworks.paintings, RijksmuseumClient(source.http).works())
        assertTrue(source.requests.isEmpty())
    }
}
