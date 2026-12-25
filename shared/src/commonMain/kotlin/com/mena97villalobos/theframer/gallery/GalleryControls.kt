package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.chip.Pill
import com.mena97villalobos.designsystem.chip.SelectChip
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.screenGutter

/** How much wider than the collection the subjects are when they share a row. */
private const val THEMES_SHARE = 1.6f
private val NoMargin = 0.dp

/**
 * What to choose from, over the pictures: the kind, a subject and the collection, each in a row of its own, and under
 * them [count], the line about the pictures, if there is anything to count. In a low window the choices share one row,
 * and the kinds stand in the top bar. [onSurprise] is null while there is no picture. The count is spoken while it
 * [speaks].
 */
@Composable
internal fun GalleryChoices(
    request: FeedRequest,
    onAsk: (GallerySearch.() -> Unit) -> Unit,
    onChooseCollection: () -> Unit,
    onSurprise: (() -> Unit)?,
    count: String?,
    speaks: Boolean,
) {
    val isLow = lowWindow
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s4)) {
        if (isLow) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignSpace.s16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThemeRow(request, onAsk, Modifier.weight(THEMES_SHARE), isLow = true)
                CollectionRow(request.source, onChooseCollection, Modifier.weight(1f))
                SurpriseButton(onSurprise)
            }
        } else {
            KindRow(request.kind, onSelect = { kind -> onAsk { showKind(kind) } })
            ThemeRow(request, onAsk)
            CollectionRow(request.source, onChooseCollection)
        }
        if (count != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionBlurb(
                    text = count,
                    modifier = Modifier.weight(1f).semantics { if (speaks) liveRegion = LiveRegionMode.Polite },
                    subdued = true,
                )
                if (!isLow) SurpriseButton(onSurprise)
            }
        }
    }
}

/** Opens one of the pictures at random. Written out: crossed arrows would promise to shuffle the list. */
@Composable
private fun SurpriseButton(onSurprise: (() -> Unit)?) {
    TextActionButton("Surprise me", onClick = { onSurprise?.invoke() }, enabled = onSurprise != null)
}

/** The kinds that have a source, as a row to choose from. */
@Composable
internal fun KindRow(
    selected: GalleryKind,
    onSelect: (GalleryKind) -> Unit,
    modifier: Modifier = Modifier,
    isEdgeToEdge: Boolean = true,
) {
    val kinds = remember { availableKinds() }
    val row = rememberLazyListState()
    LaunchedEffect(selected) { row.reveal(kinds.indexOf(selected)) }
    ChipRow(row, modifier, isEdgeToEdge) {
        items(kinds, key = { it.name }) { kind ->
            SelectChip(text = kind.label, selected = kind == selected, onClick = { onSelect(kind) })
        }
    }
}

/**
 * Subjects to start from, those of the kind on the screen first; any other takes the gallery to its own kind. In a low
 * window, where no field shows what was searched for, that comes before them, and a tap clears it as it does a subject.
 */
@Composable
private fun ThemeRow(
    request: FeedRequest,
    onAsk: (GallerySearch.() -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    isLow: Boolean = false,
) {
    val themes = remember(request.kind) { themesFor(request.kind, availableSources()) }
    val ownSearch = request.query.takeIf { isLow && it.isNotBlank() && themes.none { it.isShownBy(request) } }
    // What comes first changes with these, so the row starts again from its beginning.
    key(request.kind, ownSearch) {
        ChipRow(rememberLazyListState(), modifier, isEdgeToEdge = !isLow) {
            if (ownSearch != null) {
                item(key = "own search") {
                    val clears = Modifier.semantics { onClick(label = "Clear search", action = null) }
                    Pill(ownSearch, selected = true, onClick = { onAsk { clear() } }, clears, Role.Button)
                }
            }
            items(themes, key = { it.label }) { theme ->
                // Squarer than the kinds above, to read as another sort of choice.
                Pill(
                    text = theme.label,
                    selected = theme.isShownBy(request),
                    onClick = { onAsk { toggle(theme) } },
                    role = Role.Button,
                )
            }
        }
    }
}

/** Which collection the pictures come from. */
@Composable
private fun CollectionRow(source: ArtSource?, onChoose: () -> Unit, modifier: Modifier = Modifier) {
    ListRow(
        title = "From: ${source?.fullName ?: ALL_COLLECTIONS}",
        modifier = modifier.bleed(RowInset),
        onClick = onChoose,
        onClickLabel = "Change",
        trailing = {
            Glyph(
                icon = DesignIcons.ChevronDown,
                contentDescription = null,
                size = DesignIconSize.inline,
                tint = LocalDesignColors.current.TextMuted,
            )
        },
    )
}

/** A row of chips that scrolls sideways: from one edge of the screen to the other, or in the space it is given. */
@Composable
private fun ChipRow(
    state: LazyListState,
    modifier: Modifier = Modifier,
    isEdgeToEdge: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val margin = if (isEdgeToEdge) screenGutter else NoMargin
    LazyRow(
        modifier = modifier.bleed(margin).fillMaxWidth().selectableGroup(),
        state = state,
        contentPadding = PaddingValues(horizontal = margin),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s8),
        content = content,
    )
}

/** Scrolls as far as it takes to show item [index] whole, and not at all when it already is. */
private suspend fun LazyListState.reveal(index: Int) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    val end = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    when {
        item == null -> animateScrollToItem(index)
        item.offset < 0 -> animateScrollBy(item.offset.toFloat())
        item.offset + item.size > end -> animateScrollBy((item.offset + item.size - end).toFloat())
    }
}
