package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.gallery.ArtSource
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.GalleryKind
import com.mena97villalobos.theframer.gallery.GalleryStart
import kotlin.test.Test
import kotlin.test.assertEquals

class RouteStackTest {
    private val credit = ArtworkCredit(
        title = "Wheat Field",
        artist = "Vincent van Gogh",
        date = "1889",
        source = "The Met",
        sourceUrl = "https://example.org/1",
        license = "CC0",
    )

    private val artwork = Artwork(
        source = ArtSource.Chicago,
        id = "16568",
        title = "Water Lilies",
        artist = "Claude Monet",
        date = "1906",
        medium = "Oil on canvas",
        dimensions = "",
        imageUrl = "https://example.org/full.jpg",
        thumbnailUrl = "https://example.org/small.jpg",
        objectUrl = "https://example.org/16568",
    )

    @Test
    fun everyRouteSurvivesTheRoundTrip() {
        val stack = listOf(
            Route.Home,
            Route.Gallery(),
            Route.Gallery(GalleryStart(GalleryKind.Photographs, "sea")),
            Route.Fit(ImageSource.Remote("https://example.org/a.jpg", credit)),
            Route.Fit(ImageSource.Local("content://media/picker/0/1")),
            Route.Saved,
            Route.Detail(artwork),
            Route.Kept(ExportedImage("/data/exports/a.jpg", 3840, 2160, 1_234_567L, credit, savedAtMillis = 5)),
            Route.Tv,
            Route.Settings,
            Route.Sources,
        )
        assertEquals(stack, decodeRoutes(encodeRoutes(stack)))
    }

    @Test
    fun anEmptySavedStackComesBackAsHome() {
        assertEquals(listOf<Route>(Route.Home), decodeRoutes(emptyList()))
    }
}
