package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.mena97villalobos.designsystem.theme.ProvideDesignTheme
import com.mena97villalobos.designsystem.theme.ThemePresets
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.fit.FitEditorScreen
import com.mena97villalobos.theframer.gallery.GalleryScreen
import com.mena97villalobos.theframer.tv.TvScreen

@Composable
fun App() {
    ProvideDesignTheme(preset = ThemePresets.Classic, dark = isSystemInDarkTheme()) {
        // Saved, so a rotation or a process restart comes back to the same screen and not to Home.
        val stack = rememberSaveable(saver = RouteStackSaver) { newRouteStack() }
        // Each screen's saveable state (the editor's crop, for one) outlives a trip to the next screen and back, and is
        // dropped when the screen is popped so a new screen at the same depth starts clean.
        val saveable = rememberSaveableStateHolder()
        val keyOf: (Int) -> String = { index -> "$index:${stack[index]::class.simpleName}" }
        val push: (Route) -> Unit = { stack.add(it) }
        val pop: () -> Unit = {
            if (stack.size > 1) {
                saveable.removeState(keyOf(stack.lastIndex))
                stack.removeAt(stack.lastIndex)
            }
        }
        PlatformBackHandler(enabled = stack.size > 1, onBack = pop)
        saveable.SaveableStateProvider(key = keyOf(stack.lastIndex)) {
            RouteContent(route = stack.last(), push = push, pop = pop)
        }
    }
}

@Composable
private fun RouteContent(route: Route, push: (Route) -> Unit, pop: () -> Unit) {
    when (route) {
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
