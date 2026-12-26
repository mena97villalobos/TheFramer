package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.settings.SettingsGroup
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.settings.SettingsSwitchRow
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.SheetHeader

/** The picture's share of the width on a phone on its side: the rest is what both buttons need next to each other. */
private const val PICTURE_SHARE = 0.4f

private const val SHOW = "Show on the TV"
private const val DELETE = "Delete from the TV"

/** What the sheet of a picture shows: what can be done with it, or one of the TV's own things to choose. */
private enum class PicturePage { Actions, Mat, Effect }

/** One picture on the TV: show it, put it in the slideshow, give it the TV's own mat or effect, or delete it. */
@Composable
internal fun TvPictureSheet(
    picture: TvPicture,
    thumbnail: ByteArray?,
    thumbnailsDone: Boolean,
    state: TvLibraryState,
    controller: TvController,
    connected: Boolean,
    onClose: () -> Unit,
) {
    val library = controller.library
    val mats by controller.mats.state.collectAsState()
    var confirming by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(PicturePage.Actions) }
    val back = { page = PicturePage.Actions }
    val open: (PicturePage) -> Unit = {
        library.clearNotice()
        page = it
        if (it == PicturePage.Effect) controller.mats.loadPreviews()
    }
    val shown: @Composable (Modifier) -> Unit = { PictureAndSupport(picture, thumbnail, thumbnailsDone, it) }
    val actions: @Composable (Modifier) -> Unit = {
        PictureActions(
            picture = picture,
            state = state,
            mats = mats,
            library = library,
            connected = connected,
            onOpen = open,
            onDelete = { confirming = true },
            modifier = it,
        )
    }
    val enabled = connected && !state.busy
    BottomSheet(
        onDismiss = if (page == PicturePage.Actions) onClose else back,
        heightFraction = sheetHeight,
        wrapContent = true,
        scrollable = true,
        paneTitle = picture.displayTitle,
    ) {
        Column(
            Modifier.fillMaxWidth().then(if (wideWindow) Modifier else Modifier.padding(bottom = DesignSpace.s24)),
            Arrangement.spacedBy(if (wideWindow) DesignSpace.s12 else DesignSpace.s16),
        ) {
            val matsNow = mats.mats
            when {
                page == PicturePage.Mat && matsNow != null -> {
                    SheetHeader(title = "TV mat", onClose = back)
                    MatPage(picture, matsNow, enabled) {
                        back()
                        controller.mats.setMat(picture.contentId, it)
                    }
                }

                page == PicturePage.Effect && mats.filters.isNotEmpty() -> {
                    SheetHeader(title = "TV effect", onClose = back)
                    EffectPage(mats, state.filters[picture.contentId], enabled) {
                        back()
                        controller.mats.setFilter(picture.contentId, it)
                    }
                }

                else -> {
                    SheetHeader(title = picture.displayTitle, onClose = onClose)
                    if (wideWindow) {
                        Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
                            shown(Modifier.weight(PICTURE_SHARE))
                            actions(Modifier.weight(1f - PICTURE_SHARE))
                        }
                    } else {
                        shown(Modifier)
                        actions(Modifier)
                    }
                }
            }
        }
    }
    if (confirming) {
        DeleteDialog(
            what = picture.title ?: "this picture",
            onConfirm = {
                confirming = false
                library.delete(setOf(picture.contentId))
            },
            onDismiss = { confirming = false },
        )
    }
}

/** The TV's own mat and effect for [picture], for a TV that has them. */
@Composable
private fun TvTouches(
    picture: TvPicture,
    filter: String?,
    mats: TvMatState,
    enabled: Boolean,
    onOpen: (PicturePage) -> Unit,
) {
    if (mats.mats == null && mats.filters.isEmpty()) return
    SettingsGroup {
        if (mats.mats != null) {
            SettingsRow(
                title = "TV mat",
                value = picture.mat.label,
                onClick = { onOpen(PicturePage.Mat) },
                enabled = enabled,
            )
        }
        if (mats.filters.isNotEmpty()) {
            SettingsRow(
                title = "TV effect",
                value = filter?.let(::filterName),
                onClick = { onOpen(PicturePage.Effect) },
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun PictureAndSupport(
    picture: TvPicture,
    thumbnail: ByteArray?,
    thumbnailsDone: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionCard {
            TvThumbnail(picture, thumbnail, thumbnailsDone, Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT))
        }
        // The title says when it was sent for a picture without a name of its own.
        if (picture.title != null) {
            val support = listOfNotNull(picture.artist, picture.sentOn?.let { "sent $it" }).joinToString(", ")
            if (support.isNotEmpty()) SectionBlurb(support, subdued = true)
        }
    }
}

@Composable
private fun PictureActions(
    picture: TvPicture,
    state: TvLibraryState,
    mats: TvMatState,
    library: TvLibraryController,
    connected: Boolean,
    onOpen: (PicturePage) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = connected && !state.busy
    val danger = LocalDesignColors.current.Danger
    val show: @Composable (String, Modifier) -> Unit = { label, sized ->
        SolidButton(label, { library.show(picture.contentId) }, sized, enabled = enabled)
    }
    val delete: @Composable (String, Modifier) -> Unit = { label, sized ->
        OutlineButton(label, onDelete, sized, danger, danger, enabled, contentPadX = DesignSpace.s12)
    }
    val slideshow: @Composable () -> Unit = {
        SettingsGroup {
            SettingsSwitchRow(
                title = "In My picks",
                support = MY_PICKS_SUPPORT,
                checked = picture.inSlideshow,
                onCheckedChange = { library.setInSlideshow(setOf(picture.contentId), it) },
                enabled = enabled,
            )
        }
    }
    val touches: @Composable () -> Unit = {
        TvTouches(picture, state.filters[picture.contentId], mats, enabled, onOpen)
    }
    val wide = wideWindow
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (wide) DesignSpace.s12 else DesignSpace.s16)) {
        if (!connected) SectionBlurb("Connect to the TV to change this picture.")
        state.notice?.takeIf { it.tone != NoticeTone.Done }?.let { NoticeBanner(it) }
        if (wide) {
            ButtonPair(SHOW, DELETE, first = show, second = delete)
            slideshow()
            touches()
        } else {
            show(SHOW, Modifier.fillMaxWidth())
            slideshow()
            touches()
            delete(DELETE, Modifier.fillMaxWidth())
        }
    }
}
