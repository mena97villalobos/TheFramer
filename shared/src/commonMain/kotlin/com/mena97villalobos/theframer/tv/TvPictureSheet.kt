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
    BottomSheet(onDismiss = onClose, wrapContent = true, scrollable = true, paneTitle = picture.displayTitle) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = DesignSpace.s24),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            SheetHeader(title = picture.displayTitle, onClose = onClose)
            if (wideWindow) {
                Row(horizontalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
                    body(Modifier.weight(1f))
                    actions(Modifier.weight(1f))
                }
            } else {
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        if (!connected) SectionBlurb("Connect to the TV to change this picture.")
        state.notice?.takeIf { it.tone != NoticeTone.Done }?.let { NoticeBanner(it) }
        SolidButton(
            text = "Show on the TV",
            onClick = { library.show(picture.contentId) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        SettingsGroup {
            SettingsSwitchRow(
                title = "In the slideshow",
                support = "Adds it to the TV's favourites, which My picks goes through.",
                checked = picture.inSlideshow,
                onCheckedChange = { library.setInSlideshow(setOf(picture.contentId), it) },
                enabled = enabled,
            )
        }
        OutlineButton(
            text = "Delete from the TV",
            onClick = onDelete,
            enabled = enabled,
            borderColor = danger,
            textColor = danger,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
