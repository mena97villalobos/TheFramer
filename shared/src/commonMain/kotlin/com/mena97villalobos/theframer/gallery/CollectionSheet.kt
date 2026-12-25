package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.RowDivider
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.sheet.BottomSheet
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.SheetHeader

internal const val ALL_COLLECTIONS = "All collections"
private const val TITLE = "Collections"

/** Chooses one collection of [kind], or, as null, all of them. */
@Composable
internal fun CollectionSheet(
    kind: GalleryKind,
    current: ArtSource?,
    onSelect: (ArtSource?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sources = remember(kind) { availableSources().filter { it.kind == kind } }
    BottomSheet(onDismiss = onDismiss, paneTitle = TITLE, wrapContent = true, scrollable = true) {
        SheetHeader(TITLE, onDismiss)
        Column(Modifier.selectableGroup()) {
            SheetRow(ALL_COLLECTIONS, isCurrent = current == null) { onSelect(null) }
            sources.forEach { source ->
                RowDivider()
                SheetRow(source.fullName, isCurrent = source == current) { onSelect(source) }
            }
        }
    }
}

@Composable
private fun SheetRow(name: String, isCurrent: Boolean, onSelect: () -> Unit) {
    ListRow(
        title = name,
        modifier = Modifier.semantics { selected = isCurrent },
        onClick = onSelect,
        onClickLabel = "Show",
        trailing = {
            if (isCurrent) {
                Glyph(
                    icon = DesignIcons.Check,
                    contentDescription = null,
                    size = DesignIconSize.inline,
                    tint = LocalDesignColors.current.Accent,
                )
            }
        },
    )
}
