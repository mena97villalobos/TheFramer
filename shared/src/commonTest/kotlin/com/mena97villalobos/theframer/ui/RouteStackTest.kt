package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.gallery.GalleryKind
import com.mena97villalobos.theframer.gallery.GalleryStart
import com.mena97villalobos.theframer.gallery.NgaCuratedArtworks
import com.mena97villalobos.theframer.gallery.galleryThemes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RouteStackTest {
    // Real works: accents, quotes, dashes and a multiplication sign in their texts, and long image addresses.
    private val artworks = NgaCuratedArtworks.artworks
    private val export = ExportedImage(
        path = "/data/user/0/com.mena97villalobos.theframer/files/exports/frame-1.jpg",
        width = 3840,
        height = 2160,
        sizeBytes = 5_234_567L,
        credit = artworks.first().credit(),
        savedAtMillis = 1_798_190_000_000,
        source = artworks.first().toImageSource(),
    )
    private val everyRoute: List<Route> = listOf(
        Route.Home,
        Route.Gallery(),
        Route.Gallery(GalleryStart(GalleryKind.Photographs, "sea")),
        artworks.first().toEditor(),
        Route.Fit(
            ImageSource.Local("content://media/picker/0/com.android.providers.media.photopicker/media/1000000019"),
        ),
        Route.Fit(
            ImageSource.Local("file:///data/user/0/com.mena97villalobos.theframer/cache/shared-pictures/shared-1"),
        ),
        Route.Fit(ImageSource.Local("file:///shared-1"), kept = """{"left":0,"margin":{"argb":-1}}"""),
        Route.Saved,
        Route.Kept(export),
        Route.Kept(export.copy(adjustment = """{"left":0,"margin":{"argb":-1}}""")),
        Route.Kept(export.copy(credit = null, source = null)),
        Route.Kept(export.copy(credit = null, source = null, hasNote = false)),
        Route.Tv,
        Route.Settings,
        Route.Sources,
        Route.Licences,
    ) + galleryThemes.map { Route.Gallery(it.start) } + artworks.map { Route.Detail(it) }

    /** What Android does with the stack when it stops the app in the background and starts it again. */
    private fun restarted(stack: RouteStack) = restored(encodeRoutes(stack.open))

    private fun restored(saved: List<String>) = RouteStack(decodeRoutes(saved))

    @Test
    fun everyScreenComesBackAfterAProcessDeath() {
        val stack = RouteStack()
        everyRoute.drop(1).forEach(stack::push)
        val back = restarted(stack)
        assertEquals(everyRoute, back.open.map { it.route })
        // What each screen saved is filed under its id, so the ids have to come back too.
        assertEquals(stack.open.map { it.id }, back.open.map { it.id })
    }

    @Test
    fun aScreenOpenedInThePlaceOfAClosedOneIsNotTheSameScreen() {
        val stack = RouteStack()
        stack.push(Route.Detail(artworks[0]))
        val closed = stack.pop()
        stack.push(Route.Detail(artworks[1]))
        assertNotEquals(closed?.id, stack.top.id)

        val back = restarted(stack)
        back.push(Route.Tv)
        assertEquals(back.open.size, back.open.map { it.id }.toSet().size)
    }

    @Test
    fun everyScreenSaysItsNameWhenItOpens() {
        val names = everyRoute.associateWith { it.spokenName(tvName = "Living room Frame") }
        assertEquals("Home", names[Route.Home])
        assertEquals("Living room Frame", names[Route.Tv])
        assertEquals("Connect your TV", Route.Tv.spokenName(tvName = null))
        assertEquals(artworks.first().title, names[Route.Detail(artworks.first())])
        assertEquals(artworks.first().title, names[Route.Kept(export)])
        assertEquals("Your photo", names[Route.Kept(export.copy(credit = null, source = null))])
        assertEquals("Adjust", names[artworks.first().toEditor()])
        names.forEach { (route, name) -> assertTrue(name.isNotBlank(), "$route") }
    }

    @Test
    fun homeIsNeverClosed() {
        val stack = RouteStack()
        assertFalse(stack.canPop)
        assertNull(stack.pop())
        assertEquals(Route.Home, stack.top.route)
    }

    @Test
    fun whatAnotherVersionSavedIsLeftOutAndNeverStopsTheApp() {
        val stack = RouteStack()
        stack.push(Route.Saved)
        val saved = encodeRoutes(stack.open)
        val unknown = saved.last().replace("Route.Saved", "Route.Gone")
        assertNotEquals(saved.last(), unknown)
        assertEquals(
            listOf<Route>(Route.Home),
            RouteStack(decodeRoutes(listOf(saved.first(), unknown))).open.map { it.route },
        )

        // The stack 0.1.3 saved: routes without ids.
        val before = listOf("""{"type":"com.mena97villalobos.theframer.ui.Route.Home"}""", "not json")
        assertEquals(listOf<Route>(Route.Home), restored(before).open.map { it.route })
    }
}
