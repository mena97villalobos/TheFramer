package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import coil3.compose.setSingletonImageLoaderFactory
import com.mena97villalobos.designsystem.theme.ProvideDesignTheme
import com.mena97villalobos.designsystem.theme.ThemePresets
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.fit.FitEditorScreen
import com.mena97villalobos.theframer.gallery.GalleryScreen
import com.mena97villalobos.theframer.gallery.galleryImageLoader
import com.mena97villalobos.theframer.tv.TvScreen

@Composable
fun App() {
    setSingletonImageLoaderFactory { context -> galleryImageLoader(context) }
    val appearance = remember { createAppearanceStore() }
    val themeMode = remember { mutableStateOf(appearance.load()) }
    val mode by themeMode
    val setMode: (ThemeMode) -> Unit = {
        themeMode.value = it
        appearance.save(it)
    }
    val services = rememberAppServices()
    ProvideDesignTheme(preset = ThemePresets.Classic, dark = mode.isDark(systemDark = isSystemInDarkTheme())) {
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
            RouteContent(
                route = stack.last(),
                services = services,
                push = push,
                pop = pop,
                themeMode = mode,
                onThemeMode = setMode,
            )
        }
    }
}

@Composable
private fun RouteContent(
    route: Route,
    services: AppServices,
    push: (Route) -> Unit,
    pop: () -> Unit,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    when (route) {
        Route.Home -> HomeScreen(
            exports = services.exports,
            saved = services.saved,
            tv = services.tv,
            onPick = { push(Route.Fit(it)) },
            onOpenGallery = { push(Route.Gallery) },
            onOpenTv = { push(Route.Tv(null)) },
            themeMode = themeMode,
            onThemeMode = onThemeMode,
        )

        is Route.Fit -> FitEditorScreen(
            source = route.source,
            exports = services.exports,
            tv = services.tv,
            onBack = pop,
            onSendToTv = { push(Route.Tv(it)) },
        )

        Route.Gallery -> GalleryScreen(
            saved = services.saved,
            onBack = pop,
            onPick = { push(Route.Fit(it)) },
        )

        is Route.Tv -> TvScreen(controller = services.tvController, image = route.image, onBack = pop)
    }
}
