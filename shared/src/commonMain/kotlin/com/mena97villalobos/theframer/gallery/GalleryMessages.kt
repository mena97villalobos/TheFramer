package com.mena97villalobos.theframer.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.InfoBanner
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.core.shimmer
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.kit.PANEL_ASPECT

private const val TRY_AGAIN = "Try again"
private const val OFFLINE = "No internet connection"
private const val TITLE_BAR = 0.9f
private const val TITLE_REST_BAR = 0.6f
private const val ARTIST_BAR = 0.5f

/** What stands where the pictures would when there are none. */
@Composable
internal fun GalleryMessage(
    phase: FeedPhase,
    request: FeedRequest,
    error: GalleryError?,
    onAsk: (GallerySearch.() -> Unit) -> Unit,
    onRetry: () -> Unit,
) {
    // Announced because it takes the place of the loading tiles while the user waits for them.
    val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (phase) {
        FeedPhase.Offline -> EmptyState(
            title = OFFLINE,
            body = "The gallery needs one. Your recent pictures can still be sent to the TV.",
            modifier = announced,
            primaryLabel = TRY_AGAIN,
            onPrimary = onRetry,
        )

        FeedPhase.NoAnswer -> EmptyState(
            title = "${request.source?.fullName ?: "The ${request.kind.keeper}s"} did not answer",
            body = request.source?.let { error?.message(it) } ?: "Try again in a moment.",
            modifier = announced,
            primaryLabel = TRY_AGAIN,
            onPrimary = onRetry,
        )

        FeedPhase.NothingFound -> EmptyState(
            title = "Nothing found for \"${request.query}\"",
            body = "Try the artist's last name, or a word from the title.",
            modifier = announced,
            primaryLabel = "Clear search",
            onPrimary = { onAsk { clear() } },
            secondaryLabel = "Search all collections".takeIf { request.source != null },
            onSecondary = { onAsk { showCollection(null) } },
        )

        FeedPhase.Loading, FeedPhase.Pictures -> Unit
    }
}

/** Over pictures from lists inside the app or seen before, while there is no connection. */
@Composable
internal fun OfflineBanner(onRetry: () -> Unit) {
    InfoBanner(
        tone = StatusTone.Warn,
        icon = DesignIcons.Offline,
        text = "$OFFLINE. Some pictures may not load.",
        actionLabel = TRY_AGAIN,
        onAction = onRetry,
        liveRegion = LiveRegionMode.Polite,
    )
}

/** The last row while some sources did not answer or some works did not load. */
@Composable
internal fun MissingBanner(notice: String, onRetry: () -> Unit) {
    InfoBanner(
        tone = StatusTone.Neutral,
        icon = DesignIcons.Info,
        text = notice,
        actionLabel = TRY_AGAIN,
        onAction = onRetry,
        liveRegion = LiveRegionMode.Polite,
    )
}

/** The last row while more is on its way. */
@Composable
internal fun ComingRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(DesignSpace.s12),
        horizontalArrangement = Arrangement.spacedBy(DesignSpace.s10, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingSpinner(contentDescription = null)
        SectionBlurb(text, subdued = true)
    }
}

/** A tile before there is anything to put on it. The line above the grid says in words that it is loading. */
@Composable
internal fun LoadingTile() {
    SectionCard(Modifier.clearAndSetSemantics {}) {
        Column(Modifier.shimmer()) {
            Box(Modifier.fillMaxWidth().aspectRatio(PANEL_ASPECT).background(LocalDesignColors.current.NeutralFill))
            Column(Modifier.padding(horizontal = DesignSpace.s12, vertical = DesignSpace.s10)) {
                LoadingLine(TITLE_BAR, sansStyle(DesignTypeScale.body, FontWeight.Medium))
                if (tileTitleLines > 1) LoadingLine(TITLE_REST_BAR, sansStyle(DesignTypeScale.body, FontWeight.Medium))
                LoadingLine(ARTIST_BAR, sansStyle(DesignTypeScale.footnote))
            }
        }
    }
}

/** A bar inside an empty line of [style], so that the tile keeps its height when the words come. */
@Composable
private fun LoadingLine(width: Float, style: TextStyle) {
    Box(Modifier.fillMaxWidth(width)) {
        BasicText(text = "", style = style)
        val bar = LocalDesignColors.current.NeutralFill
        Box(Modifier.matchParentSize().padding(vertical = DesignSpace.s2).background(bar))
    }
}
