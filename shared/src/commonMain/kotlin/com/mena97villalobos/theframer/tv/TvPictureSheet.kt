package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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

/** One picture on the TV: show it, put it in the slideshow, or delete it. */
@Composable
internal fun TvPictureSheet(
    picture: TvPicture,
    thumbnail: ByteArray?,
    thumbnailsDone: Boolean,
    state: TvLibraryState,
    library: TvLibraryController,
    connected: Boolean,
    onClose: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val body: @Composable (Modifier) -> Unit = { PictureAndSupport(picture, thumbnail, thumbnailsDone, it) }
    val actions: @Composable (Modifier) -> Unit = {
        PictureActions(picture, state, library, connected, onDelete = { confirming = true }, modifier = it)
    }
    BottomSheet(
        onDismiss = onClose,
        heightFraction = sheetHeight,
        wrapContent = true,
        scrollable = true,
        paneTitle = picture.displayTitle,
    ) {
        if (wideWindow) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(DesignSpace.s12)) {
                SheetHeader(title = picture.displayTitle, onClose = onClose)
                Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
                    body(Modifier.weight(PICTURE_SHARE))
                    actions(Modifier.weight(1f - PICTURE_SHARE))
                }
            }
        } else {
            Column(Modifier.padding(bottom = DesignSpace.s24), Arrangement.spacedBy(DesignSpace.s16)) {
                SheetHeader(title = picture.displayTitle, onClose = onClose)
                body(Modifier)
                actions(Modifier)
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
    library: TvLibraryController,
    connected: Boolean,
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
                title = "In the slideshow",
                support = "Adds it to the TV's favourites, which My picks goes through.",
                checked = picture.inSlideshow,
                onCheckedChange = { library.setInSlideshow(setOf(picture.contentId), it) },
                enabled = enabled,
            )
        }
    }
    val wide = wideWindow
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (wide) DesignSpace.s12 else DesignSpace.s16)) {
        if (!connected) SectionBlurb("Connect to the TV to change this picture.")
        state.notice?.takeIf { it.tone != NoticeTone.Done }?.let { NoticeBanner(it) }
        if (wide) {
            ButtonPair(SHOW, DELETE, first = show, second = delete)
            slideshow()
        } else {
            show(SHOW, Modifier.fillMaxWidth())
            slideshow()
            delete(DELETE, Modifier.fillMaxWidth())
        }
    }
}
