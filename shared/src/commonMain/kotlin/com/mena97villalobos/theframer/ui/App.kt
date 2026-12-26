package com.mena97villalobos.theframer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import coil3.compose.setSingletonImageLoaderFactory
import com.mena97villalobos.designsystem.overlay.LocalOverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHost
import com.mena97villalobos.designsystem.overlay.OverlayHostContent
import com.mena97villalobos.designsystem.overlay.ToastHost
import com.mena97villalobos.designsystem.overlay.inertBehindOverlays
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.ProvideDesignTheme
import com.mena97villalobos.designsystem.theme.ThemePreset
import com.mena97villalobos.designsystem.theme.ThemePresets
import com.mena97villalobos.designsystem.tokens.DesignMotion
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.PlatformBackHandler
import com.mena97villalobos.theframer.core.rememberShareImage
import com.mena97villalobos.theframer.fit.FitEditorScreen
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.ArtworkScreen
import com.mena97villalobos.theframer.gallery.GalleryScreen
import com.mena97villalobos.theframer.gallery.SavedScreen
import com.mena97villalobos.theframer.gallery.galleryImageLoader
import com.mena97villalobos.theframer.gallery.shownTitle
import com.mena97villalobos.theframer.kit.InkPress
import com.mena97villalobos.theframer.send.OneTapExports
import com.mena97villalobos.theframer.send.SendRequest
import com.mena97villalobos.theframer.send.SendSheet
import com.mena97villalobos.theframer.send.UncroppedPreview
import com.mena97villalobos.theframer.send.tvName
import com.mena97villalobos.theframer.tv.TvScreen

/**
 * The Classic look, with sheets and dialogs a step above the page in the dark: there they had the page's own colour,
 * and only a hairline said where they begin. The right place for this is the design system, whose dark scheme calls
 * them raised but gives them no raised colour. Once it does, Classic itself is enough here.
 */
internal val FramerPreset = ThemePreset(
    name = "TheFramer",
    lightColors = ThemePresets.Classic.lightColors,
    darkColors = ThemePresets.Classic.darkColors.let { it.copy(SheetBg = it.Elevated, DialogBg = it.Elevated) },
    metrics = ThemePresets.Classic.metrics,
)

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
    val stack = rememberSaveable(saver = RouteStackSaver) { RouteStack() }
    ProvideDesignTheme(preset = FramerPreset, dark = mode.isDark(systemDark = isSystemInDarkTheme())) {
        AppFrame(services, onFindTv = { if (stack.top.route != Route.Tv) stack.push(Route.Tv) }) {
            SharedPictures(
                onOpen = {
                    // The sheet of the last send would lie over the editor, as if the new picture had been sent.
                    services.send.close()
                    stack.push(Route.Fit(it))
                },
                onRefuse = { services.toasts.show(it) },
            )
            val tv by services.tv.status.collectAsState()
            RouteHost(stack, nameOf = { it.spokenName(tv.tvName) }) { route, navigator ->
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
            // Clear of the buttons that several screens pin to the bottom edge.
            ToastHost(services.toasts.host, bottomClearance = DesignSpace.s40 * 2)
            OverlayHostContent(overlays)
        }
    }
}

/** Where a screen can go: forward to a route, or back. */
internal class Navigator(val push: (Route) -> Unit, val pop: () -> Unit)

/** Draws the top of [stack]; system back pops it. [nameOf] is what a screen reader says when a screen opens. */
@Composable
private fun RouteHost(
    stack: RouteStack,
    nameOf: (Route) -> String,
    content: @Composable (Route, Navigator) -> Unit,
) {
    // Each screen's saveable state (the editor's crop, for one) outlives a trip to the next screen and back, and is
    // dropped when the screen is popped.
    val saveable = rememberSaveableStateHolder()
    val navigator = remember(stack) {
        Navigator(push = stack::push, pop = { stack.pop()?.let { saveable.removeState(it.id) } })
    }
    PlatformBackHandler(enabled = stack.canPop, onBack = navigator.pop)
    AnimatedContent(
        targetState = stack.top,
        contentKey = { it.id },
        transitionSpec = { overOneAnother(opening = targetState.id > initialState.id, depth = targetState.id) },
        label = "screen",
    ) { open ->
        // One screen fading over another is nothing a screen reader notices by itself.
        Box(Modifier.fillMaxSize().semantics { paneTitle = nameOf(open.route) }) {
            saveable.SaveableStateProvider(key = open.id) { content(open.route, navigator) }
        }
    }
}

/**
 * A screen that opens fades in over the one before, which stays whole under it until then, and one that closes fades
 * out over it: the ground never shows through two half-drawn screens. When the phone asks for less motion,
 * DesignMotion makes both a plain cut.
 */
private fun overOneAnother(opening: Boolean, depth: Int): ContentTransform = ContentTransform(
    targetContentEnter = if (opening) fadeIn(DesignMotion.enter()) else EnterTransition.None,
    initialContentExit = fadeOut(if (opening) snap(delayMillis = DesignMotion.medium) else DesignMotion.exit()),
    targetContentZIndex = depth.toFloat(),
    sizeTransform = null,
)

@Composable
private fun RouteContent(
    route: Route,
    services: AppServices,
    navigator: Navigator,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    val sendArtwork: (Artwork) -> Unit = { services.send.send(it.toSendRequest(services.oneTap)) }
    val openArtwork: (Artwork) -> Unit = { navigator.push(Route.Detail(it)) }
    val share = rememberShareImage()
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
            onAdjust = { navigator.push(route.artwork.toEditor()) },
            onSearch = { navigator.push(Route.Gallery(it)) },
            onSaveToPhotos = { services.copyToPhotos(route.artwork) },
            onShare = { services.withFileOf(route.artwork) { file -> share(file, route.artwork.shownTitle) } },
            onBack = navigator.pop,
            toasts = services.toasts,
        )

        is Route.Fit -> FitEditorScreen(
            source = route.source,
            exports = services.exports,
            lastMargin = services.lastMargin,
            palette = services.palette,
            toasts = services.toasts,
            onSend = services.send::send,
            onBack = navigator.pop,
            thumbnail = route.thumbnail,
            kept = route.kept,
        )

        is Route.Kept -> KeptScreen(image = route.image, services = services, navigator = navigator)

        Route.Tv -> TvScreen(
            controller = services.tvController,
            toasts = services.toasts,
            onBack = navigator.pop,
            onPickPhoto = { navigator.push(Route.Fit(it)) },
            onOpenGallery = { navigator.push(Route.Gallery()) },
        )

        Route.Settings -> SettingsScreen(
            tv = services.tv,
            themeMode = themeMode,
            onThemeMode = onThemeMode,
            navigator = navigator,
        )

        Route.Sources -> SourcesScreen(onBack = navigator.pop)

        Route.Licences -> LicencesScreen(onBack = navigator.pop)
    }
}

/** Sends this artwork as it comes: its default crop, which fills the TV. */
private fun Artwork.toSendRequest(files: OneTapExports): SendRequest =
    SendRequest(shownTitle, UncroppedPreview(previewUrl)) { files.fileFor(toImageSource()) }

/** The editor on this artwork, with the copy the phone has already until the full picture is there. */
internal fun Artwork.toEditor(): Route.Fit = Route.Fit(toImageSource(), thumbnail = thumbnailUrl)
