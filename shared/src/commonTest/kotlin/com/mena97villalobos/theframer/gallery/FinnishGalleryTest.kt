package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val PAINTINGS = """
    {"fields":["id","title","artist","date","medium","width","height","image","keywords"],"featured":["455337"],
     "items":[
       ["455337","Winter Landscape, Sunset","Fanny Churberg","1878","Oil on canvas",3543,2254,"1359997",
         "fence evening sunset snow countryside"],
       ["490001","Rantakuva","Eero Järnefelt","","Oil on canvas",4000,2700,"3009301","shore"]]}
"""

class FinnishGalleryTest {
    private val works = BundledWorks(::finnishPainting) { PAINTINGS }

    @Test
    fun aRowBecomesAnArtworkWithItsThreePicturesAndItsPage() = runTest {
        val sunset = works.find("").single()

        val images = "https://kokoelma.kansallisgalleria.fi/media-assets/1/jpg"
        assertEquals(ArtSource.Fng, sunset.source)
        assertEquals("$images/4000/1359997.jpg", sunset.imageUrl)
        assertEquals("$images/1000/1359997.jpg", sunset.previewUrl)
        assertEquals("$images/500/1359997.jpg", sunset.thumbnailUrl)
        assertEquals("https://kokoelma.kansallisgalleria.fi/en/object/455337", sunset.objectUrl)
        assertEquals(3543 to 2254, sunset.width to sunset.height)
        assertEquals(CC0, sunset.license)
    }

    @Test
    fun theKeywordsFindWhatTheTitleDoesNotSay() = runTest {
        assertEquals(listOf("455337"), works.find("snow").map { it.id })
    }

    @Test
    fun aNameIsFoundWithoutItsAccentsAndAnUnknownDateStaysBlank() = runTest {
        val shore = works.find("jarnefelt").single()

        assertEquals("490001", shore.id)
        assertEquals("", shore.date)
    }
}
