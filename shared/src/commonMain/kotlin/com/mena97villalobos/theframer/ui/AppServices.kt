package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.mena97villalobos.theframer.core.createTextStore
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.LastMargin
import com.mena97villalobos.theframer.fit.MarginPalette
import com.mena97villalobos.theframer.fit.createExportFiles
import com.mena97villalobos.theframer.gallery.SavedArtworks
import com.mena97villalobos.theframer.kit.Toasts
import com.mena97villalobos.theframer.send.OneTapExports
import com.mena97villalobos.theframer.send.SendController
import com.mena97villalobos.theframer.tv.ControllerTvLink
import com.mena97villalobos.theframer.tv.TvController
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.createTvPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** What lives as long as the app is open and is shared by its screens. */
@Stable
internal class AppServices(
    /** The one connection to the TV, for the TV screen. */
    val tvController: TvController,
    /** The same connection, for the screens that only send to it or say how it stands. */
    val tv: TvLink,
    /** Puts a picture on the TV in one step; its sheet is drawn over every screen. */
    val send: SendController,
    val saved: SavedArtworks,
    val exports: ExportLibrary,
    /** The files "Send to TV" makes out of an artwork nobody adjusted. */
    val oneTap: OneTapExports,
    /** What the editor offers for the next picture's margin. */
    val lastMargin: LastMargin,
    /** What the colours of a margin look like. */
    val palette: MarginPalette,
    /** Short messages that outlive the screen that sent them. */
    val toasts: Toasts,
)

@Composable
internal fun rememberAppServices(): AppServices {
    val scope = rememberCoroutineScope()
    val services = remember {
        val platform = createTvPlatform()
        val palette = MarginPalette(createTextStore("tv-mat-colours"), scope)
        val controller = TvController(platform, scope, onMatColours = { colours ->
            palette.learn(colours.associate { it.name to it.argb })
        })
        val link = ControllerTvLink(controller, platform, scope)
        val toasts = Toasts(scope)
        val exports = ExportLibrary(createExportFiles(), scope)
        AppServices(
            tvController = controller,
            tv = link,
            send = SendController(link, scope) { toasts.show(it) },
            saved = SavedArtworks(createTextStore("saved-artworks"), scope),
            exports = exports,
            oneTap = OneTapExports(exports),
            lastMargin = LastMargin(createTextStore("last-margin"), scope),
            palette = palette,
            toasts = toasts,
        )
    }
    DisposableEffect(services) {
        // The composition's scope is gone by the time this runs, and closing the channel suspends.
        onDispose { CoroutineScope(Dispatchers.Default).launch { services.tvController.close() } }
    }
    return services
}
