package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.mena97villalobos.theframer.core.createTextStore
import com.mena97villalobos.theframer.fit.ExportLibrary
import com.mena97villalobos.theframer.fit.createExportFiles
import com.mena97villalobos.theframer.gallery.SavedArtworks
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
    val saved: SavedArtworks,
    val exports: ExportLibrary,
)

@Composable
internal fun rememberAppServices(): AppServices {
    val scope = rememberCoroutineScope()
    val services = remember {
        val platform = createTvPlatform()
        val controller = TvController(platform, scope)
        AppServices(
            tvController = controller,
            tv = ControllerTvLink(controller, platform, scope),
            saved = SavedArtworks(createTextStore("saved-artworks"), scope),
            exports = ExportLibrary(createExportFiles(), scope),
        )
    }
    DisposableEffect(services) {
        // The composition's scope is gone by the time this runs, and closing the channel suspends.
        onDispose { CoroutineScope(Dispatchers.Default).launch { services.tvController.close() } }
    }
    return services
}
