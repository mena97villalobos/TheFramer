package com.mena97villalobos.theframer.gallery

import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CC_BY = "Creative Commons Attribution 4.0 International License"
private const val ESO = "https://cdn.eso.org/images"

/** A record as the archives send it, cut to the fields that are read. Texts are JSON already. */
private fun record(
    id: String = "potw1240a",
    title: String = "Iconic, conical Licancabur watches over Chajnantor",
    credit: String = "ESO/B. Tafreshi (twanight.org)",
    type: String = "Photographic",
    rights: String = CC_BY,
    size: String = "8293,5529",
    bytes: Long = 5_524_522,
    publication: String? = "$ESO/publicationjpg/$id.jpg",
) = """
    {"Distance":[null,null],"Spatial.Quality":null,"ID":"$id","Title":"$title","Credit":"$credit",
     "Date":"2012-10-01T10:00:00","Type":"$type","Rights":"$rights",
     "ReferenceURL":"https://www.eso.org/public/images/$id/",
     "formats_url":{"publicationjpg":${publication?.let { "\"$it\"" }},"large":"$ESO/large/$id.jpg",
       "screen":"$ESO/screen/$id.jpg","thumb700x":"$ESO/thumb700x/$id.jpg"},
     "Resources":[{"ResourceType":"Original","FileSize":34809374,"Dimensions":[8293,5529]},
       {"ResourceType":"Large","FileSize":$bytes,"Dimensions":[$size]},
       {"ResourceType":"Small","FileSize":194702,"Dimensions":[1280.0,853.0]}]}"""

private fun archive(vararg records: String) = FakeSource {
    respond("[${records.joinToString(",")}]", headers = headersOf(HttpHeaders.ContentType, "text/plain"))
}

private suspend fun found(vararg records: String): List<Artwork> =
    AstronomyArchive.eso(archive(*records).http).search("volcano", 0).artworks

class AstronomyArchiveTest {
    @Test
    fun aRecordThatCallsItselfPlainTextBecomesAnArtwork() = runTest {
        assertEquals(
            Artwork(
                source = ArtSource.Eso,
                id = "potw1240a",
                title = "Iconic, conical Licancabur watches over Chajnantor",
                artist = "ESO/B. Tafreshi (twanight.org)",
                date = "2012",
                medium = "Photograph",
                dimensions = "",
                imageUrl = "$ESO/publicationjpg/potw1240a.jpg",
                previewUrl = "$ESO/screen/potw1240a.jpg",
                thumbnailUrl = "$ESO/thumb700x/potw1240a.jpg",
                objectUrl = "https://www.eso.org/public/images/potw1240a/",
                width = 4000,
                height = 2667,
            ),
            found(record()).single(),
        )
    }

    @Test
    fun theCreditTravelsWholeAndTheLicenceIsCcBy() = runTest {
        val credit = "ESA/Webb, NASA & CSA, M. ReiterAcknowledgement: M. H. Özsaraç"

        val artwork = found(record(credit = credit)).single()

        assertEquals("ESA/Webb, NASA & CSA, M. Reiter Acknowledgement: M. H. Özsaraç", artwork.credit().artist)
        assertEquals(CC_BY_4, artwork.credit().license)
    }

    @Test
    fun onlyFreePhotographsAndTelescopePicturesAreKept() = runTest {
        val works = found(
            record("photo"),
            record("nebula", type = "Observation"),
            record("collage", type = "Collage"),
            record("drawing", type = "Artwork"),
            record("owned", rights = "Copyright of the photographer"),
            record("unknown", rights = ""),
        )

        assertEquals(listOf("photo" to "Photograph", "nebula" to "Telescope image"), works.map { it.id to it.medium })
    }

    @Test
    fun smallTallAndVeryWidePicturesAreDropped() = runTest {
        val works = found(
            record("small", size = "2999,2000"),
            record("tall", size = "3419,4978"),
            record("strip", size = "34188,11215"),
            record("fits", size = "3000.0,2000.0"),
            record("unknown", size = ""),
        )

        assertEquals(listOf("fits"), works.map { it.id })
    }

    @Test
    fun withoutAPrintCopyAnOriginalOfUpTo25MegabytesIsTaken() = runTest {
        val works = found(
            record("light", publication = null, bytes = 25_000_000),
            record("heavy", publication = null, bytes = 25_000_001),
        )

        assertEquals(listOf("$ESO/large/light.jpg"), works.map { it.imageUrl })
        assertEquals(8293, works.single().width)
    }

    @Test
    fun textsWrittenAsPythonBytesAreTurnedBack() {
        assertEquals("Cat’s Head Nebula", """b'Cat\xe2\x80\x99s Head Nebula'""".plainText())
        assertEquals("""Barnard's "Loop"""", """b"Barnard\'s \"Loop\""""".plainText())
        assertEquals("one two \\ three", """b'one\ntwo\t\\ three'""".plainText())
        assertEquals("M. H. Özsaraç", """b'M. H. \xc3\x96zsara\xc3\xa7'""".plainText())
    }

    @Test
    fun otherTextsStayAsTheyAre() {
        assertEquals("Clem & Adri Bacri-Normier/ESO", "Clem  & Adri Bacri-Normier/ESO ".plainText())
        assertEquals("b'half a literal", "b'half a literal".plainText())
        assertEquals("""C:\new""", """C:\new""".plainText())
    }

    @Test
    fun aTitleLosesItsFootnoteStar() = runTest {
        assertEquals("The volcano Llullaillaco", found(record(title = "The volcano Llullaillaco*")).single().title)
    }

    @Test
    fun laterPagesHaveAddressesOfTheirOwnInEachArchive() = runTest {
        val source = archive()

        AstronomyArchive.eso(source.http).search("milky way", 0)
        AstronomyArchive.eso(source.http).search("milky way", 1)
        AstronomyArchive.webb(source.http).search("carina", 1)

        assertEquals(
            listOf(
                "https://www.eso.org/public/images/json/?search=milky+way",
                "https://www.eso.org/public/images/json/list/2/?search=milky+way",
                "https://esawebb.org/images/json/page/2/?search=carina",
            ),
            source.requests.map { it.url.toString() },
        )
    }

    @Test
    fun aFullPageOfRecordsMeansThereMayBeAnother() = runTest {
        val full = archive(*Array(100) { record("r$it", type = if (it < 5) "Photographic" else "Chart") })

        val page = AstronomyArchive.eso(full.http).search("alma", 0)

        assertEquals(5, page.artworks.size)
        assertTrue(page.hasMore)
        assertEquals(false, AstronomyArchive.eso(archive(record()).http).search("alma", 0).hasMore)
    }

    @Test
    fun aMissingPageEndsTheListOnlyAfterTheFirst() = runTest {
        val missing = FakeSource("<html>Not found</html>", HttpStatusCode.NotFound)
        val collection = BundledCollection(
            ArtSource.EsaSpace,
            BundledWorks(::esaPicture) { NOTHING },
            AstronomyArchive.webb(missing.http)::search,
        )

        assertEquals(ArtPage(emptyList(), hasMore = false), AstronomyArchive.webb(missing.http).search("x", 1))
        assertEquals(GalleryError.Server, collection.failure("x"))
    }

    @Test
    fun aSearchMayTakeAMinute() = runTest {
        val source = archive()

        AstronomyArchive.eso(source.http).search("volcano", 0)

        val limits = source.request.getCapabilityOrNull(HttpTimeoutCapability)
        assertEquals(60_000, limits?.requestTimeoutMillis)
        // The server is silent all that while, which has a limit of its own.
        assertEquals(60_000, limits?.socketTimeoutMillis)
    }

    @Test
    fun aSearchThatIsGivenUpGoesOnAndIsThereTheNextTime() = runTest {
        val answered = CompletableDeferred<Unit>()
        val source = FakeSource {
            answered.await()
            json("[${record()}]")
        }
        val archive = AstronomyArchive.eso(source.http)

        assertNull(withTimeoutOrNull(4_000) { archive.search("volcano", 0) })
        answered.complete(Unit)

        assertEquals(listOf("potw1240a"), archive.search("volcano", 0).artworks.map { it.id })
        assertEquals(1, source.requests.size)
    }

    @Test
    fun aSearchThatFailedIsAskedForAgain() = runTest {
        var isUp = false
        val source = FakeSource { if (isUp) json("[${record()}]") else json("{}", HttpStatusCode.BadGateway) }
        val archive = AstronomyArchive.eso(source.http)

        assertFailsWith<GalleryFailure> { archive.search("volcano", 0) }
        isUp = true

        assertEquals(1, archive.search("volcano", 0).artworks.size)
    }

    @Test
    fun aBundledPictureIsReadFromItsOwnArchive() = runTest {
        val works = BundledWorks(::esaPicture) { HUBBLE }.find("")

        val images = "https://cdn.esahubble.org/archives/images"
        assertEquals("$images/publicationjpg/heic2007a.jpg", works.single().imageUrl)
        assertEquals("$images/thumb700x/heic2007a.jpg", works.single().thumbnailUrl)
        assertEquals("https://esahubble.org/images/heic2007a/", works.single().objectUrl)
        assertEquals("NASA, ESA, and STScI", works.single().artist)
        assertEquals("2020", works.single().date)
    }

    @Test
    fun theHubbleArchiveIsNeverSearched() = runTest {
        val source = archive()
        val collection = BundledCollection(
            ArtSource.EsaSpace,
            BundledWorks(::esaPicture) { HUBBLE },
            AstronomyArchive.webb(source.http)::search,
        )

        collection.page("tapestry", 0)
        collection.page("galaxy", 0)

        assertTrue(source.requests.isNotEmpty())
        assertNull(source.requests.firstOrNull { "hubble" in it.url.host })
    }

    private companion object {
        const val NOTHING = """{"fields":["id"],"featured":[],"items":[]}"""
        const val HUBBLE = """
            {"fields":["id","title","credit","date","width","height","site","keywords"],"featured":["heic2007a"],
             "items":[["heic2007a","Tapestry of Blazing Starbirth","NASA, ESA, and STScI","2020-04-24",4000,2748,
               "esa-hubble",""]]}
        """
    }
}
