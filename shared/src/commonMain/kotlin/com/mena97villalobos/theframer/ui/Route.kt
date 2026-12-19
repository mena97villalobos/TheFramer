package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource

/** The app's screens. Each feature package owns its own screen; this file only routes between them. */
sealed interface Route {
    data object Home : Route
    data class Fit(val source: ImageSource) : Route
    data object Gallery : Route
    data class Tv(val image: ExportedImage?) : Route
}
