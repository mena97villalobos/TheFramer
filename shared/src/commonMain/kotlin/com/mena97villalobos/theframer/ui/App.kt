package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import coil3.compose.setSingletonImageLoaderFactory
import com.mena97villalobos.designsystem.overlay.LocalOverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHostContent
import com.mena97villalobos.designsystem.overlay.ToastHost
import com.mena97villalobos.designsystem.overlay.inertBehindOverlays
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.ProvideDesignTheme
import com.mena97villalobos.designsystem.theme.ThemePresets
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.FitEditorScreen
import com.mena97villalobos.theframer.fit.exportDefault
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.ArtworkScreen
import com.mena97villalobos.theframer.gallery.GalleryScreen
import com.mena97villalobos.theframer.gallery.SavedScreen
import com.mena97villalobos.theframer.gallery.galleryImageLoader
import com.mena97villalobos.theframer.kit.InkPress
import com.mena97villalobos.theframer.send.SendRequest
import com.mena97villalobos.theframer.send.SendSheet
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
    // Saved, so a rotation or a process restart comes back to the same screen and not to Home.
    val stack = rememberSaveable(saver = RouteStackSaver) { newRouteStack() }
    ProvideDesignTheme(preset = ThemePresets.Classic, dark = mode.isDark(systemDark = isSystemInDarkTheme())) {
        AppFrame(services, onFindTv = { if (stack.last() != Route.Tv) stack.add(Route.Tv) }) {
            SharedPictures(onOpen = { stack.add(Route.Fit(it)) }, onRefuse = { services.toasts.show(it) })
            RouteStack(stack) { route, navigator ->
                RouteContent(route, services, navigator, themeMode = mode, onThemeMode = setMode)
            }
        }
    }
}

/**
 * What every screen shares: press feedback, toasts, and one overlay host over the whole window, so that sheets and
 * dialogs cover the top bar too and the send sheet stays open from one screen to the next.
 */
@Composable
private fun AppFrame(services: AppServices, onFindTv: () -> Unit, content: @Composable () -> Unit) {
    val overlays = remember { OverlayHost() }
    CompositionLocalProvider(
        LocalIndication provides InkPress(LocalDesignColors.current.Ink),
        LocalOverlayHost provides overlays,
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().inertBehindOverlays(overlays)) { content() }
            SendSheet(services.send, services.tv, onFindTv)
            ToastHost(services.toasts.host)
            OverlayHostContent(overlays)
        }
    }
}

/** Where a screen can go: forward to a route, or back. */
internal class Navigator(val push: (Route) -> Unit, val pop: () -> Unit)

/** Draws the top of [stack]; system back pops it. */
@Composable
private fun RouteStack(stack: SnapshotStateList<Route>, content: @Composable (Route, Navigator) -> Unit) {
    // Each screen's saveable state (the editor's crop, for one) outlives a trip to the next screen and back, and is
    // dropped when the screen is popped so a new screen at the same depth starts clean.
    val saveable = rememberSaveableStateHolder()
    val keyOf: (Int) -> String = { index -> "$index:${stack[index]::class.simpleName}" }
    val navigator = remember(stack) {
        Navigator(
            push = { stack.add(it) },
            pop = {
                if (stack.size > 1) {
                    saveable.removeState(keyOf(stack.lastIndex))
                    stack.removeAt(stack.lastIndex)
                }
            },
        )
    }
    PlatformBackHandler(enabled = stack.size > 1, onBack = navigator.pop)
    saveable.SaveableStateProvider(key = keyOf(stack.lastIndex)) { content(stack.last(), navigator) }
}

@Composable
private fun RouteContent(
    route: Route,
    services: AppServices,
    navigator: Navigator,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    val sendArtwork: (Artwork) -> Unit = { services.send.send(it.toSendRequest(services.exports)) }
    val openArtwork: (Artwork) -> Unit = { navigator.push(Route.Detail(it)) }
    when (route) {
        Route.Home -> HomeScreen(services = services, navigator = navigator, onSend = sendArtwork)

        is Route.Gallery -> GalleryScreen(
            start = route.start,
            onOpen = openArtwork,
            onOpenSavedList = { navigator.push(Route.Saved) },
            onBack = navigator.pop,
        )

        Route.Saved -> SavedScreen(
            saved = services.saved,
            onOpen = openArtwork,
            onBrowse = { navigator.push(Route.Gallery()) },
            onBack = navigator.pop,
        )

        is Route.Detail -> ArtworkScreen(
            artwork = route.artwork,
            saved = services.saved,
            onSend = { sendArtwork(route.artwork) },
            onAdjust = { navigator.push(Route.Fit(route.artwork.toImageSource())) },
            onBack = navigator.pop,
        )

        is Route.Fit -> FitEditorScreen(
            source = route.source,
            exports = services.exports,
            toasts = services.toasts,
            onSend = services.send::send,
            onBack = navigator.pop,
        )

        is Route.Kept -> KeptScreen(image = route.image, services = services, navigator = navigator)

        Route.Tv -> TvScreen(services.tvController, toasts = services.toasts, onBack = navigator.pop)

        Route.Settings -> SettingsScreen(
            tv = services.tv,
            themeMode = themeMode,
            onThemeMode = onThemeMode,
            navigator = navigator,
        )

        Route.Sources -> SourcesScreen(onBack = navigator.pop)
    }
}

/** Sends this artwork as it comes: its default crop, which fills the TV. The file it makes joins [exports]. */
private fun Artwork.toSendRequest(exports: ExportLibrary): SendRequest =
    SendRequest(title = title, preview = previewUrl) { exportDefault(toImageSource()).also { exports.refresh() } }
