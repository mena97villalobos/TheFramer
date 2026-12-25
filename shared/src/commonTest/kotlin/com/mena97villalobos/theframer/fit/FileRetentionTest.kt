package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.saveable.SaverScope
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileRetentionTest {
    @Test
    fun keepsOnlyTheNewestExports() {
        val files = (1..EXPORTS_KEPT + 3).map { StoredFile("frame-$it.jpg", modifiedMillis = it * 1000L) }.shuffled()
        val pruned = filesBeyondNewest(files, EXPORTS_KEPT)
        assertEquals(listOf("frame-3.jpg", "frame-2.jpg", "frame-1.jpg"), pruned.map { it.name })
    }

    @Test
    fun listsTheNewestFirst() {
        val files = (1..4).map { StoredFile("frame-$it.jpg", modifiedMillis = it * 1000L) }.shuffled()
        assertEquals(listOf("frame-4.jpg", "frame-3.jpg"), newestFiles(files, 2).map { it.name })
    }

    @Test
    fun keepsEverythingUnderTheLimit() {
        val files = (1..4).map { StoredFile("frame-$it.jpg", it.toLong()) }
        assertTrue(filesBeyondNewest(files, EXPORTS_KEPT).isEmpty())
    }

    @Test
    fun equalTimesFallBackToTheName() {
        val files = listOf(StoredFile("frame-1.jpg", 5), StoredFile("frame-2.jpg", 5))
        assertEquals(listOf("frame-1.jpg"), filesBeyondNewest(files, 1).map { it.name })
    }

    @Test
    fun downloadsOlderThanADayAreStale() {
        val now = 10 * DOWNLOAD_MAX_AGE_MILLIS
        val files = listOf(
            StoredFile("fresh", now - 1000),
            StoredFile("edge", now - DOWNLOAD_MAX_AGE_MILLIS),
            StoredFile("old", now - DOWNLOAD_MAX_AGE_MILLIS - 1),
        )
        assertEquals(listOf("old"), filesOlderThan(files, now, DOWNLOAD_MAX_AGE_MILLIS).map { it.name })
    }

    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    @Test
    fun cropStateRoundTripsThroughItsSaver() {
        val state = CropState(zoom = 2.5, centerX = 1234.5, centerY = 678.25)
        val saved = with(CropStateSaver) { scope.save(state) }
        assertEquals(state, CropStateSaver.restore(saved!!))
        assertNull(with(CropStateSaver) { scope.save(null) })
    }

    @Test
    fun exportedImageRoundTripsWithTheSourceCredit() {
        val credit = ArtworkCredit("Title", "Artist", "1889", "The Met", "https://example.org", "CC0")
        val saver = exportedImageSaver(credit)
        val image = ExportedImage("/data/frame-1.jpg", 3840, 2160, 2_000_000L, credit)
        val saved = with(saver) { scope.save(image) }
        assertEquals(image, saver.restore(saved!!))
        assertNull(with(saver) { scope.save(null) })
    }
}
