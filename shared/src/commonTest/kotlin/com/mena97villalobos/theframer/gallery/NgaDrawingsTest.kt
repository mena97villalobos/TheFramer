package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val TIGER = """
    {"fields":["id","title","artist","date","medium","width","height","image","page"],"featured":["6493"],
     "items":[["6493","Tiger","Eugène Delacroix","c. 1830","watercolor",5216,2955,
       "058a7bde-bfc9-4202-8016-dd97663952ea","tiger"]]}
"""

class NgaDrawingsTest {
    @Test
    fun aRowBecomesAnArtworkWithItsThreePicturesAndItsPage() = runTest {
        val tiger = BundledWorks(::ngaDrawing) { TIGER }.find("").single()

        val image = "https://api.nga.gov/iiif/058a7bde-bfc9-4202-8016-dd97663952ea/full"
        assertEquals("$image/!3840,3840/0/default.jpg", tiger.imageUrl)
        assertEquals("$image/!1200,1200/0/default.jpg", tiger.previewUrl)
        assertEquals("$image/!600,600/0/default.jpg", tiger.thumbnailUrl)
        assertEquals("https://www.nga.gov/artworks/6493-tiger", tiger.objectUrl)
        assertEquals(listOf("Tiger", "Eugène Delacroix", "c. 1830"), listOf(tiger.title, tiger.artist, tiger.date))
        assertEquals(5216 to 2955, tiger.width to tiger.height)
        assertEquals(CC0, tiger.license)
    }
}
