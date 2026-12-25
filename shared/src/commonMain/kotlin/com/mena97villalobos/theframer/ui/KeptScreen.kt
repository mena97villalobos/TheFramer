package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.screenGutter
import com.mena97villalobos.theframer.send.SendRequest

/** A picture exported before: send it again without going through the editor. */
@Composable
internal fun KeptScreen(
    image: ExportedImage,
    services: AppServices,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        modifier = modifier,
        topBar = {
            TopBar(title = image.displayTitle(), navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack))
        },
        bottomBar = {
            SolidButton(
                text = "Send to TV",
                onClick = { services.send.send(image.toSendRequest()) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = screenGutter, vertical = DesignSpace.s12),
            )
        },
    ) {
        Picture(image.fileUrl(), image.displayTitle(), Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT))
    }
}

/** The artwork's title, or a plain name for the user's own photo. */
internal fun ExportedImage.displayTitle(): String = credit?.title ?: "Your photo"

/** This file as the image loader takes it. */
internal fun ExportedImage.fileUrl(): String = "file://$path"

/** Sends this file as it is. */
internal fun ExportedImage.toSendRequest(): SendRequest = SendRequest(displayTitle(), fileUrl()) { this }
