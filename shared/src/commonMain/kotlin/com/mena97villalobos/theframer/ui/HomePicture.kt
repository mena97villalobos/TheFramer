package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import com.mena97villalobos.designsystem.button.ButtonPair
import com.mena97villalobos.designsystem.button.GhostIconButton
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.MonoLabel
import com.mena97villalobos.designsystem.component.SectionBlurb
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.theme.sansStyle
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.designsystem.tokens.DesignTypeScale
import com.mena97villalobos.theframer.core.OnForeground
import com.mena97villalobos.theframer.core.localEpochDay
import com.mena97villalobos.theframer.gallery.Artwork
import com.mena97villalobos.theframer.gallery.byline
import com.mena97villalobos.theframer.gallery.shownTitle
import com.mena97villalobos.theframer.kit.FramerIcons
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.TvView
import com.mena97villalobos.theframer.kit.TvViewState
import kotlin.math.roundToInt

private const val TITLE_LINES = 2

/** The least of its pane a picture takes, as one part in so many; below that the pane scrolls instead. */
private const val SMALLEST_PICTURE = 3

/** Which picture Home shows: [day]'s own, or the one "Show another" stepped to [skips] times that day. */
private data class DayChoice(val day: Long, val skips: Int = 0)

private val DayChoiceSaver = listSaver<DayChoice, Any>(
    save = { listOf(it.day, it.skips) },
    restore = { DayChoice(day = it[0] as Long, skips = it[1] as Int) },
)

/** The picture of the day and the step to the next one. [artwork] is null when no picture is wide enough. */
@Stable
internal class DayPicture(val artwork: Artwork?, val onShowAnother: () -> Unit)

/**
 * The picture of the day out of [pictures]. Stepping to another one lasts as long as the app is open, and ends with the
 * day: a new day starts with its own picture.
 */
@Composable
internal fun rememberDayPicture(pictures: List<Artwork>): DayPicture {
    var choice by rememberSaveable(stateSaver = DayChoiceSaver) { mutableStateOf(DayChoice(localEpochDay())) }
    OnForeground {
        val today = localEpochDay()
        if (choice.day != today) choice = DayChoice(today)
    }
    val order = remember(pictures, choice.day) { picturesOfTheDay(pictures, choice.day) }
    val artwork = if (order.isEmpty()) null else order[choice.skips % order.size]
    return remember(artwork) { DayPicture(artwork) { choice = choice.copy(skips = choice.skips + 1) } }
}

/** What the picture of the day leads to. */
internal class DayPictureActions(val onOpen: () -> Unit, val onSend: () -> Unit, val onAdjust: () -> Unit)

/**
 * [artwork] as the TV shows it, its name, and what to do with it. The picture runs to the edges, and [textModifier]
 * keeps the rest off them. With a [room], the height it should all fit into, the picture is only as large as the name
 * and the buttons leave it.
 */
@Composable
internal fun DayPictureCard(
    artwork: Artwork,
    actions: DayPictureActions,
    onShowAnother: () -> Unit,
    modifier: Modifier = Modifier,
    pictureModifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    room: Dp = Dp.Unspecified,
) {
    val view = remember(artwork.key) { TvViewState() }
    // Coming back is when the phone is likely to be online again.
    OnForeground { if (view.hasFailed) view.retry() }
    val picture: @Composable () -> Unit = {
        Box(pictureModifier) {
            TvView(
                model = artwork.previewUrl,
                // Its title is read with the caption below; this says what the tap opens.
                contentDescription = "Picture of the day",
                modifier = Modifier.clickable(
                    enabled = !view.hasFailed,
                    onClickLabel = "Open",
                    role = Role.Button,
                    onClick = actions.onOpen,
                ),
                standIn = artwork.thumbnailUrl,
                state = view,
            )
            if (view.hasFailed) OfflinePicture(view::retry, Modifier.matchParentSize())
        }
    }
    val text: @Composable () -> Unit = {
        Column(textModifier) {
            DayCaption(artwork, onShowAnother)
            ButtonPair(
                firstLabel = "Send to TV",
                secondLabel = "Adjust",
                first = { label, slot -> SolidButton(label, actions.onSend, slot, enabled = !view.hasFailed) },
                second = { label, slot ->
                    OutlineButton(
                        text = label,
                        onClick = actions.onAdjust,
                        modifier = slot,
                        enabled = !view.hasFailed,
                        contentPadX = DesignSpace.s12,
                    )
                },
                modifier = Modifier.padding(top = DesignSpace.s16),
            )
        }
    }
    PictureOverText(picture, text, room, modifier)
}

/** Measures the [text] first, so that [picture] can be given what it leaves of the [room]. */
@Composable
private fun PictureOverText(
    picture: @Composable () -> Unit,
    text: @Composable () -> Unit,
    room: Dp,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(picture, text), modifier = modifier) { (pictures, texts), constraints ->
        val words = texts.first().measure(constraints.copy(minHeight = 0))
        val width = if (room.isSpecified) {
            pictureWidth(constraints.maxWidth, room.roundToPx() - words.height)
        } else {
            constraints.maxWidth
        }
        val shown = pictures.first().measure(Constraints.fixedWidth(width))
        layout(constraints.maxWidth, shown.height + words.height) {
            shown.placeRelative(0, 0)
            words.placeRelative(0, shown.height)
        }
    }
}

/** The width of a picture in the TV's shape that is [height] tall, in a pane [pane] wide: at least a third of it. */
internal fun pictureWidth(pane: Int, height: Int): Int =
    (height * PANEL_ASPECT).roundToInt().coerceIn(pane / SMALLEST_PICTURE, pane)

@Composable
private fun DayCaption(artwork: Artwork, onShowAnother: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The picture above already says it to a screen reader.
            MonoLabel("Picture of the day", Modifier.weight(1f).clearAndSetSemantics {})
            // The button is wider than its glyph; moved so that the glyph ends where the buttons below do.
            GhostIconButton(FramerIcons.Shuffle, "Show another", onShowAnother, Modifier.offset(x = DesignSpace.s12))
        }
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {
                heading()
                // "Show another" keeps the focus, so the new picture is said out loud.
                liveRegion = LiveRegionMode.Polite
            },
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s4),
        ) {
            BasicText(
                text = artwork.shownTitle,
                style = displayStyle(DesignTypeScale.title, FontWeight.Bold),
                // Its own screen has all of it.
                overflow = TextOverflow.Ellipsis,
                maxLines = TITLE_LINES,
            )
            SectionBlurb(artwork.byline)
        }
    }
}

/** In the picture's place when it is not on the phone and cannot be fetched. */
@Composable
private fun OfflinePicture(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalDesignColors.current
    Column(
        modifier = modifier.background(colors.NeutralFill).padding(DesignSpace.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = "The picture of the day needs an internet connection.",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = sansStyle(DesignTypeScale.body, color = colors.TextSubtler).copy(textAlign = TextAlign.Center),
        )
        TextActionButton("Try again", onRetry)
    }
}
