package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.core.tapTarget
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignStroke
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.gallery.GalleryTheme
import com.mena97villalobos.theframer.kit.ArtTile
import com.mena97villalobos.theframer.kit.largeText
import com.mena97villalobos.theframer.kit.screenGutter

private const val TILE_FACTOR = 4
private const val LARGE_TILE_FACTOR = 6

/** One picture of a rail, whatever it stands for; [key] is unique in its rail. */
internal data class RailItem(
    val key: String,
    val title: String,
    val support: String,
    val model: Any?,
    val onOpen: () -> Unit,
)

/** A titled row of [items] that scrolls sideways past the screen's edge, with a way to [onSeeAll] of them. */
@Composable
internal fun PictureRail(
    title: String,
    items: List<RailItem>,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    // Two tiles and the edge of a third on a phone, so that it shows there is more.
    val tileWidth = DesignSpace.s40 * if (largeText) LARGE_TILE_FACTOR else TILE_FACTOR
    val state = rememberLazyListState()
    val first = items.firstOrNull()?.key
    var knownFirst by rememberSaveable { mutableStateOf(first) }
    LaunchedEffect(first) {
        // A list holds its place when something comes in before it, which would hide the picture that was just sent.
        if (first != knownFirst) {
            knownFirst = first
            state.scrollToItem(0)
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
        Row(
            modifier = Modifier
                .padding(horizontal = screenGutter)
                .heightIn(min = LocalDesignMetrics.current.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel(title, Modifier.weight(1f))
            if (onSeeAll != null) TextActionButton("See all", onSeeAll)
        }
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = screenGutter),
            horizontalArrangement = Arrangement.spacedBy(DesignSpace.s12),
        ) {
            items(items, key = { it.key }) { item ->
                ArtTile(item.title, item.support, item.model, item.onOpen, Modifier.width(tileWidth))
            }
        }
    }
}

/** The gallery's subjects in a row that scrolls sideways; each opens the gallery on it. */
@Composable
internal fun SubjectRow(subjects: List<GalleryTheme>, onOpen: (GalleryTheme) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = screenGutter),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
    ) {
        items(subjects, key = { it.label }) { subject -> SubjectChip(subject.label, { onOpen(subject) }) }
    }
}

/** A SelectChip's look without its state: this one leads somewhere, so it is a button and never "not selected". */
@Composable
private fun SubjectChip(label: String, onClick: () -> Unit) {
    val colors = LocalDesignColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.CardBg)
            .border(DesignStroke.hairline, colors.ControlBorder, CircleShape)
            .clickable(onClickLabel = "Open", role = Role.Button, onClick = onClick)
            .tapTarget()
            .padding(horizontal = DesignSpace.s15, vertical = DesignSpace.s9),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = sansStyle(DesignTypeScale.bodySmall, FontWeight.Medium, colors.TextSubtle))
    }
}
