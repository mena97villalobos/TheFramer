package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.serialization.Serializable

/** The app's screens. Each feature package owns its own screen; this file only routes between them. */
@Serializable
sealed interface Route {
    @Serializable
    data object Home : Route

    @Serializable
    data class Fit(val source: ImageSource) : Route

    @Serializable
    data object Gallery : Route

    @Serializable
    data class Tv(val image: ExportedImage?) : Route
}
