package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.Glyph

private const val TITLE_LINES = 3

/**
 * What it is, who made it and of what. Only the title may be cut, since the details repeat it: the line under it is,
 * for some pictures, the credit their licence asks for.
 */
@Composable
internal fun ArtworkCaption(artwork: Artwork, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
        BasicText(
            text = artwork.shownTitle,
            modifier = Modifier.semantics { heading() },
            style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
            overflow = TextOverflow.Ellipsis,
            maxLines = TITLE_LINES,
        )
        if (artwork.byline.isNotBlank()) SectionBlurb(artwork.byline)
        if (artwork.medium.isNotBlank()) SectionBlurb(artwork.medium, subdued = true)
    }
}

/** The way from a picture somebody likes to the next one: the gallery on this artist, in the same kind. */
@Composable
internal fun MoreByArtist(artwork: Artwork, onSearch: (GalleryStart) -> Unit, modifier: Modifier = Modifier) {
    val name = artwork.artistQuery ?: return
    ListRow(
        title = "More by $name",
        modifier = modifier.bleed(RowInset),
        onClick = { onSearch(GalleryStart(artwork.source.kind, query = name)) },
        onClickLabel = "Search",
    )
}

/** The museum's own facts, closed until asked for. [onOpenPage] opens the page they come from. */
@Composable
internal fun ArtworkDetails(artwork: Artwork, onOpenPage: () -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        ListRow(
            title = "Details",
            modifier = Modifier.bleed(RowInset).semantics { stateDescription = if (open) "Open" else "Closed" },
            onClick = { open = !open },
            onClickLabel = if (open) "Close" else "Open",
            trailing = {
                Glyph(
                    icon = if (open) DesignIcons.ChevronUp else DesignIcons.ChevronDown,
                    contentDescription = null,
                    size = DesignIconSize.inline,
                    tint = LocalDesignColors.current.TextMuted,
                )
            },
        )
        if (open) {
            Column(
                modifier = Modifier.padding(vertical = DesignSpace.s8),
                verticalArrangement = Arrangement.spacedBy(DesignSpace.s14),
            ) {
                Fact("Full title", artwork.title)
                Fact("Collection", artwork.source.creditName)
                if (artwork.dimensions.isNotBlank()) Fact("Size of the original", artwork.dimensions)
                Fact("Licence", artwork.license)
                if (artwork.objectUrl.isNotBlank()) {
                    OutlineButton(
                        text = "Open the ${artwork.source.kind.keeper}'s page",
                        onClick = onOpenPage,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
