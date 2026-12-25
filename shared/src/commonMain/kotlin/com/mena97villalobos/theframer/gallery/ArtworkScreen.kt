package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.Picture
import com.mena97villalobos.theframer.kit.screenGutter

/** One artwork as the TV would show it, with its facts, saving it, and the two things to do with it. */
@Composable
internal fun ArtworkScreen(
    artwork: Artwork,
    saved: SavedArtworks,
    onSend: () -> Unit,
    onAdjust: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val all by saved.saved.collectAsState()
    val isSaved = all.any { it.key == artwork.key }
    val colors = LocalDesignColors.current
    ScreenScaffold(
        modifier = modifier,
        topBar = {
            TopBar(
                title = "",
                navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack),
                actions = {
                    GhostIconButton(
                        icon = if (isSaved) FramerIcons.StarFilled else DesignIcons.Star,
                        contentDescription = if (isSaved) "Remove from saved" else "Save this picture",
                        onClick = { saved.toggle(artwork) },
                        tint = if (isSaved) colors.Accent else colors.Ink,
                    )
                },
            )
        },
        bottomBar = {
            ButtonPair(
                firstLabel = "Send to TV",
                secondLabel = "Adjust",
                first = { label, slot -> SolidButton(label, onSend, slot) },
                second = { label, slot -> OutlineButton(label, onAdjust, slot, contentPadX = DesignSpace.s12) },
                modifier = Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s12),
            )
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Picture(
                model = artwork.thumbnailUrl,
                contentDescription = "${artwork.title} by ${artwork.artist}",
                modifier = Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT),
            )
            Column(
                modifier = Modifier.padding(horizontal = screenGutter, vertical = DesignSpace.s16),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s8),
            ) {
                BasicText(
                    text = artwork.title,
                    modifier = Modifier.semantics { heading() },
                    style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
                )
                SectionBlurb(listOf(artwork.artist, artwork.date).filter { it.isNotBlank() }.joinToString(", "))
                if (artwork.medium.isNotBlank()) SectionBlurb(artwork.medium, subdued = true)
                SectionBlurb(artwork.source.creditName, subdued = true)
            }
        }
    }
}
