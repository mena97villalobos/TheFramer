package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.mena97villalobos.designsystem.theme.ProvideDesignTheme
import com.mena97villalobos.designsystem.theme.ThemePresets
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.fit.FitEditorScreen
import com.mena97villalobos.theframer.gallery.GalleryScreen
import com.mena97villalobos.theframer.tv.TvScreen

@Composable
fun App() {
    ProvideDesignTheme(preset = ThemePresets.Classic, dark = isSystemInDarkTheme()) {
        val stack = remember { mutableStateListOf<Route>(Route.Home) }
        val push: (Route) -> Unit = { stack.add(it) }
        val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        PlatformBackHandler(enabled = stack.size > 1, onBack = pop)
        when (val route = stack.last()) {
            Route.Home -> HomeScreen(
                onPick = { push(Route.Fit(it)) },
                onOpenGallery = { push(Route.Gallery) },
                onOpenTv = { push(Route.Tv(null)) },
            )

            is Route.Fit -> FitEditorScreen(
                source = route.source,
                onBack = pop,
                onSendToTv = { push(Route.Tv(it)) },
            )

            Route.Gallery -> GalleryScreen(
                onBack = pop,
                onPick = { push(Route.Fit(it)) },
            )

            is Route.Tv -> TvScreen(image = route.image, onBack = pop)
        }
    }
}
