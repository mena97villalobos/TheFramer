package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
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

    @Test
    fun everyRouteSurvivesTheRoundTrip() {
        val stack = listOf(
            Route.Home,
            Route.Gallery,
            Route.Fit(ImageSource.Remote("https://example.org/a.jpg", credit)),
            Route.Fit(ImageSource.Local("content://media/picker/0/1")),
            Route.Tv(ExportedImage("/data/exports/a.jpg", 3840, 2160, 1_234_567L, credit)),
            Route.Tv(null),
        )
        assertEquals(stack, decodeRoutes(encodeRoutes(stack)))
    }

    @Test
    fun anEmptySavedStackComesBackAsHome() {
        assertEquals(listOf<Route>(Route.Home), decodeRoutes(emptyList()))
    }
}
