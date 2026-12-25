package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun asset(list: String): String = File("src/androidMain/assets/gallery/$list").readText()

/** The files that ship with the app, as they are in the APK. */
class BundledListsTest {
    private val lists: List<Pair<String, (BundledRow) -> Artwork>> = listOf(
        NGA_DRAWINGS_LIST to ::ngaDrawing,
        FINNISH_PAINTINGS_LIST to ::finnishPainting,
        ESO_LIST to ::esoPicture,
        ESA_LIST to ::esaPicture,
        EARTH_LIST to ::earthPicture,
        CONGRESS_PHOTOGRAPHS_LIST to ::congressPhotograph,
        CONGRESS_MAPS_LIST to ::congressMap,
    )

    private fun parsed(list: String): JsonObject = Json.parseToJsonElement(asset(list)).jsonObject

    private fun JsonObject.texts(name: String): List<String> =
        getValue(name).jsonArray.map { it.jsonPrimitive.content }

    private fun JsonObject.rows(): List<JsonArray> = getValue("items").jsonArray.map { it.jsonArray }

    private suspend fun artworks(list: String, toArtwork: (BundledRow) -> Artwork, query: String): List<Artwork> =
        BundledWorks(toArtwork) { asset(list) }.find(query)

    @Test
    fun everyListInTheAppIsTestedHere() {
        val shipped = File("src/androidMain/assets/gallery").list().orEmpty().sorted()

        assertEquals(lists.map { (name, _) -> name }.sorted(), shipped)
    }

    @Test
    fun everyRowFillsEveryColumnAndNothingIsNull() = lists.forEach { (name, _) ->
        val list = parsed(name)
        val columns = list.texts("fields").size
        list.rows().forEach { row ->
            assertEquals(columns, row.size, "$name: $row")
            assertTrue(row.all { it is JsonPrimitive && it.content != "null" }, "$name: $row")
        }
    }

    @Test
    fun idsAreUniqueAndEveryFeaturedOneExists() = lists.forEach { (name, _) ->
        val list = parsed(name)
        val ids = list.rows().map { it.first().jsonPrimitive.content }
        val featured = list.texts("featured")

        assertEquals(ids.size, ids.toSet().size, name)
        assertEquals(featured.size, featured.toSet().size, name)
        assertEquals(emptyList(), featured - ids.toSet(), name)
        assertTrue(featured.isNotEmpty(), name)
    }

    @Test
    fun everyFeaturedWorkIsCompleteWideAndBig() = runTest {
        lists.forEach { (name, toArtwork) ->
            artworks(name, toArtwork, query = "").forEach { work ->
                val what = "$name: ${work.id}"
                assertTrue(work.title.isNotBlank(), what)
                assertTrue(
                    listOf(work.imageUrl, work.previewUrl, work.thumbnailUrl, work.objectUrl)
                        .all { it.startsWith("https://") && ' ' !in it },
                    what,
                )
                assertTrue(work.width >= MIN_FEATURED_WIDTH, "$what is ${work.width} px wide")
                assertTrue(work.width >= work.height * MIN_FEATURED_SHAPE, "$what is ${work.width}x${work.height}")
            }
        }
    }

    @Test
    fun audubonFindsHavellsPlatesAndHomerHisWatercoloursFirst() = runTest {
        val birds = artworks(NGA_DRAWINGS_LIST, ::ngaDrawing, "audubon")
        val homer = artworks(NGA_DRAWINGS_LIST, ::ngaDrawing, "Homer").take(10)

        assertTrue(birds.size >= 50 && birds.all { "Audubon" in it.artist }, "${birds.size}")
        assertTrue(homer.all { it.artist == "Winslow Homer" && "watercolor" in it.medium }, "$homer")
    }

    @Test
    fun theLibraryOfCongressHasLighthousesAndMapsOfTheWorld() = runTest {
        val lighthouses = artworks(CONGRESS_PHOTOGRAPHS_LIST, ::congressPhotograph, "lighthouse")
        val worlds = artworks(CONGRESS_MAPS_LIST, ::congressMap, "world")

        assertTrue(lighthouses.size >= 5, "${lighthouses.map { it.title }}")
        assertTrue(worlds.size >= 5, "${worlds.map { it.title }}")
        assertTrue((lighthouses + worlds).all { it.license.length > 20 && it.license.endsWith(".") })
    }

    @Test
    fun everySpacePictureHasTheCreditItAsksFor() = runTest {
        val pictures = artworks(ESO_LIST, ::esoPicture, "") + artworks(ESA_LIST, ::esaPicture, "")

        assertEquals(emptyList(), pictures.filter { it.artist.isBlank() || it.license != CC_BY_4 })
    }

    private companion object {
        /** The narrowest a picture may be to lead a list: 1.2 times enlarged on the 3840 px panel. */
        const val MIN_FEATURED_WIDTH = 3200

        /** How wide for its height a picture must be for the TV's shape to keep most of it. */
        const val MIN_FEATURED_SHAPE = 1.2
    }
}
