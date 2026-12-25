package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val LIST = """
    {"about":"made for this test","fields":["id","title","artist","date","medium","width","keywords"],
     "featured":["3","1"],
     "items":[
       ["1","The Fortress of Königstein","Bernardo Bellotto","1756","oil on canvas",4000,"castle hill"],
       ["2","Chelsea Hospital","Paul Sandby","","watercolor",3900,"river building"],
       ["3","Boats on the Beach","Eugène Boudin","1890","oil on panel",5000,"sea sand"],
       ["4","The Sea at Dusk","Winslow Homer","1883","watercolor",4100,""],
       ["5","Homer's House","after Paul Sandby","1790","etching",3840,"sea"]]}
"""

private fun rowAsWork(row: BundledRow) = Artwork(
    source = ArtSource.NgaDrawings,
    id = row["id"],
    title = row["title"],
    artist = row["artist"],
    date = row["date"],
    medium = row["medium"],
    dimensions = row["dimensions"],
    imageUrl = "https://example.test/${row["id"]}",
    thumbnailUrl = "https://example.test/${row["id"]}/small",
    objectUrl = "https://example.test/${row["id"]}/page",
    width = row.number("width"),
    height = row.number("height"),
)

class BundledWorksTest {
    private var reads = 0
    private val works = BundledWorks(::rowAsWork) {
        reads++
        LIST
    }

    private suspend fun found(query: String): List<String> = works.find(query).map { it.id }

    @Test
    fun blankMeansTheFeaturedWorksInTheirOwnOrder() = runTest {
        assertEquals(listOf("3", "1"), found(""))
        assertEquals(listOf("3", "1"), found("  "))
    }

    @Test
    fun theListIsReadOnce() = runTest {
        found("")
        found("sea")
        found("homer")

        assertEquals(1, reads)
    }

    @Test
    fun aRowIsReadByTheNamesOfItsColumns() = runTest {
        val boats = works.find("").first()

        assertEquals("Boats on the Beach", boats.title)
        assertEquals(5000, boats.width)
        // The list has no such columns.
        assertEquals("", boats.dimensions)
        assertEquals(0, boats.height)
    }

    @Test
    fun accentsDoNotMatterInTheQueryOrTheWork() = runTest {
        assertEquals(listOf("1"), found("konigstein"))
        assertEquals(listOf("3"), found("Eugene BOUDIN"))
    }

    @Test
    fun wordsMatchInAnyOrderAndAllMustMatch() = runTest {
        assertEquals(listOf("4"), found("homer sea dusk"))
        assertEquals(emptyList(), found("homer konigstein"))
    }

    @Test
    fun aWordInTheTitleLeadsThenOneInTheFactsThenAPartOfAWord() = runTest {
        // "The Sea at Dusk", the two whose keywords name the sea, and Chelsea.
        assertEquals(listOf("4", "3", "5", "2"), found("sea"))
    }

    @Test
    fun aQueryWithoutWordsFindsNothing() = runTest {
        assertEquals(emptyList(), found("?!"))
    }

    @Test
    fun aSearchThatFindsNearlyEverythingStops() = runTest {
        val rows = (1..500).joinToString(",") { """["$it","Village $it"]""" }
        val many = BundledWorks(::rowAsWork) { """{"fields":["id","title"],"featured":[],"items":[$rows]}""" }

        assertEquals((1..400).map { "$it" }, many.find("village").map { it.id })
    }

    @Test
    fun aFeaturedIdTheListLacksIsLeftOut() = runTest {
        val list = BundledWorks(::rowAsWork) { """{"fields":["id"],"featured":["9","1"],"items":[["1"]]}""" }

        assertEquals(listOf("1"), list.find("").map { it.id })
    }

    @Test
    fun aBrokenFileFailsAsSomethingUnreadable() = runTest {
        val broken = BundledWorks(::rowAsWork) { """{"fields":["id"],"featu""" }

        val failure = assertFailsWith<SerializationException> { broken.find("") }

        assertEquals(GalleryError.Malformed, classifyGalleryError(failure))
    }
}
