package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val IIIF = "https://tile.loc.gov/image-services/iiif"
private const val LIGHTHOUSE = "service:pnp:highsm:43000:43012"
private const val CAPRI = "master:pnp:ppmsc:06400:06435u"

private suspend fun photograph(image: String, width: Int, medium: String): Artwork {
    val list = """
        {"fields":["id","title","artist","date","medium","width","height","image","rights"],"featured":["1"],
         "items":[["1","A view","","1899","$medium",$width,2700,"$image","No known restrictions on publication."]]}
    """
    return BundledWorks(::congressPhotograph) { list }.find("").single()
}

class LibraryOfCongressTest {
    @Test
    fun aBigPictureIsAskedForAtTheTvsWidthAndASmallerOneAsItIs() = runTest {
        // Asking for more pixels than there are is an error on that server.
        assertEquals(
            "$IIIF/$LIGHTHOUSE/full/3840,/0/default.jpg",
            photograph(LIGHTHOUSE, 3840, "Digital photograph").imageUrl,
        )
        assertEquals(
            "$IIIF/$LIGHTHOUSE/full/full/0/default.jpg",
            photograph(LIGHTHOUSE, 3839, "Digital photograph").imageUrl,
        )
    }

    @Test
    fun aPhotochromLosesItsCardAndIsMeasuredWithoutIt() = runTest {
        val big = photograph(CAPRI, 4086, "Photochrom print")
        val small = photograph(CAPRI, 4085, "Photochrom print")

        assertEquals("$IIIF/$CAPRI/pct:3,3,94,94/3840,/0/default.jpg", big.imageUrl)
        assertEquals("$IIIF/$CAPRI/pct:3,3,94,94/full/0/default.jpg", small.imageUrl)
        assertEquals(3839 to 2538, small.width to small.height)
    }

    @Test
    fun theServerMakesTheSmallCopiesOfAServiceFile() = runTest {
        val work = photograph(LIGHTHOUSE, 8688, "Digital photograph")

        assertEquals("$IIIF/$LIGHTHOUSE/full/600,/0/default.jpg", work.thumbnailUrl)
        assertEquals("$IIIF/$LIGHTHOUSE/full/1200,/0/default.jpg", work.previewUrl)
    }

    @Test
    fun aMasterFileHasReadyMadeCopiesAlsoWithALongerPath() = runTest {
        val copies = "https://tile.loc.gov/storage-services/service/pnp"
        val capri = photograph(CAPRI, 3520, "Photochrom print")
        val autumn = photograph("master:pnp:det:4a30000:4a31000:4a31700:4a31706u", 3600, "Photochrom print")

        assertEquals("$copies/ppmsc/06400/06435r.jpg", capri.thumbnailUrl)
        assertEquals("$copies/ppmsc/06400/06435v.jpg", capri.previewUrl)
        assertEquals("$copies/det/4a30000/4a31000/4a31700/4a31706r.jpg", autumn.thumbnailUrl)
    }

    @Test
    fun theLibrarysOwnWordsAreTheLicence() = runTest {
        val work = photograph(LIGHTHOUSE, 8688, "Digital photograph")

        assertEquals("No known restrictions on publication.", work.credit().license)
        assertEquals("Library of Congress", work.credit().source)
        assertEquals("https://www.loc.gov/item/1/", work.objectUrl)
    }

    @Test
    fun aMapBelongsToTheMaps() = runTest {
        val list = """
            {"fields":["id","title","image","width"],"featured":[],"items":[["m","The World","service:x",9000]]}
        """

        val map = BundledWorks(::congressMap) { list }.find("world").single()

        assertEquals(ArtSource.LocMaps, map.source)
        assertEquals("$IIIF/service:x/full/3840,/0/default.jpg", map.imageUrl)
    }
}
