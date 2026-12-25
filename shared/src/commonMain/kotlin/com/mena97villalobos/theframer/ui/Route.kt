package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.GalleryStart
import kotlinx.serialization.Serializable

/** The app's screens. Each feature package owns its own screen; this file only routes between them. */
@Serializable
sealed interface Route {
    @Serializable
    data object Home : Route

    /** Browse and search. */
    @Serializable
    data class Gallery(val start: GalleryStart = GalleryStart()) : Route

    /** The artworks the user saved. */
    @Serializable
    data object Saved : Route

    /** One artwork, before it is sent or adjusted. */
    @Serializable
    data class Detail(val artwork: Artwork) : Route

    /** The crop editor. [thumbnail] is the address of a small copy, which stands in while the picture is fetched. */
    @Serializable
    data class Fit(val source: ImageSource, val thumbnail: String? = null) : Route

    /** A picture exported before, still on the phone. */
    @Serializable
    data class Kept(val image: ExportedImage) : Route

    /** What is on the TV, its slideshow and the connection. */
    @Serializable
    data object Tv : Route

    @Serializable
    data object Settings : Route

    /** Where the pictures come from and their licences. */
    @Serializable
    data object Sources : Route
}
