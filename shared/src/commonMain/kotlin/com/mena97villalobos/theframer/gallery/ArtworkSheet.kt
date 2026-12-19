package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import coil3.compose.AsyncImage
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.data.FactList
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.sheet.SheetScaffold
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale

/** The detail view of one painting: a larger image, its facts, the credit line and the Fit to Frame button. */
@Composable
internal fun ArtworkSheet(artwork: Artwork, onDismiss: () -> Unit, onFit: () -> Unit) {
    BottomSheet(onDismiss = onDismiss, paneTitle = artwork.title, scrollable = true) {
        SheetScaffold(title = artwork.title, onClose = onDismiss, closeLabel = "Close") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = DesignSpace.s24),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
            ) {
                AsyncImage(
                    model = artwork.thumbnailUrl,
                    contentDescription = "${artwork.title}, ${artwork.artist}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
                FactList {
                    Fact(label = "Artist", value = artwork.artist)
                    if (artwork.date.isNotBlank()) Fact(label = "Date", value = artwork.date)
                    if (artwork.medium.isNotBlank()) Fact(label = "Medium", value = artwork.medium)
                    Fact(label = "Credit", value = MET_SOURCE_NAME)
                    if (artwork.objectUrl.isNotBlank()) SourceLink(artwork.objectUrl)
                }
                SolidButton(text = "Fit to Frame", onClick = onFit, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SourceLink(url: String) {
    val uriHandler = LocalUriHandler.current
    Fact(label = "Source") {
        BasicText(
            text = url,
            style = sansStyle(
                size = DesignTypeScale.body,
                weight = FontWeight.Medium,
                color = LocalDesignColors.current.Accent,
            ).copy(textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable(role = Role.Button) { uriHandler.openUri(url) },
        )
    }
}
