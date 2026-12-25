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
import com.mena97villalobos.designsystem.button.OutlineButton
import com.mena97villalobos.designsystem.button.SolidButton
import com.mena97villalobos.designsystem.button.TextActionButton
import com.mena97villalobos.designsystem.component.MonoLabel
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
import com.mena97villalobos.theframer.kit.PANEL_ASPECT
import com.mena97villalobos.theframer.kit.TvView
import com.mena97villalobos.theframer.kit.TvViewState
import com.mena97villalobos.theframer.kit.largeText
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

/** The picture on Home and the step to the next one. [shown] is null when no picture is wide enough. */
@Stable
internal class DayPicture(val shown: ShownPicture?, val onShowAnother: () -> Unit)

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
    val shown = shownPicture(order, choice.skips)
    return remember(shown) { DayPicture(shown) { choice = choice.copy(skips = choice.skips + 1) } }
}

/** What the picture on Home leads to. */
internal class DayPictureActions(val onOpen: () -> Unit, val onSend: () -> Unit, val onAdjust: () -> Unit)

/**
 * [shown] as the TV shows it, its name, and what to do with it. The picture runs to the edges, and [textModifier]
 * keeps the rest off them. With a [room], the height it should all fit into, the picture is only as large as the name
 * and the buttons leave it.
 */
@Composable
internal fun DayPictureCard(
    shown: ShownPicture,
    actions: DayPictureActions,
    onShowAnother: () -> Unit,
    modifier: Modifier = Modifier,
    pictureModifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    room: Dp = Dp.Unspecified,
) {
    val artwork = shown.artwork
    val view = remember(artwork.key) { TvViewState() }
    // Coming back is when the phone is likely to be online again.
    OnForeground { if (view.hasFailed) view.retry() }
    val picture: @Composable () -> Unit = {
        Box(pictureModifier) {
            TvView(
                model = artwork.previewUrl,
                // Its title is read with the caption below; this says what the tap opens.
                contentDescription = shown.label,
                modifier = Modifier.clickable(
                    enabled = !view.hasFailed,
                    onClickLabel = "Open",
                    role = Role.Button,
                    onClick = actions.onOpen,
                ),
                standIn = artwork.thumbnailUrl,
                state = view,
            )
            if (view.hasFailed) OfflinePicture(shown.offlineLine, view::retry, Modifier.matchParentSize())
        }
    }
    val text: @Composable () -> Unit = {
        Column(textModifier) {
            // On a phone on its side large text leaves no height for second lines and the buttons.
            DayCaption(shown, brief = room.isSpecified && largeText, onShowAnother)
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
    // Large text leaves the picture too small to hold the way to get it, which is worth more than two buttons that are
    // off: it may push them down.
    PictureOverText(picture, text, room = if (view.hasFailed && largeText) Dp.Unspecified else room, modifier)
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
private fun DayCaption(shown: ShownPicture, brief: Boolean, onShowAnother: () -> Unit) {
    val artwork = shown.artwork
    Column {
        LabelRow(shown.label, onShowAnother)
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
                maxLines = if (brief) 1 else TITLE_LINES,
            )
            BasicText(
                text = artwork.byline,
                style = sansStyle(DesignTypeScale.bodySmall, color = LocalDesignColors.current.TextSubtle),
                overflow = TextOverflow.Ellipsis,
                maxLines = if (brief) 1 else Int.MAX_VALUE,
            )
        }
    }
}

/** [label] with the step to another picture at the end of its line, or under it when large text fills the line. */
@Composable
private fun LabelRow(label: String, onShowAnother: () -> Unit) {
    // The picture above already says it to a screen reader.
    val silent = Modifier.clearAndSetSemantics {}
    if (largeText) {
        Column {
            MonoLabel(label, silent.padding(top = DesignSpace.s12))
            // The button is wider than its words; moved so that they start where the lines around them do.
            TextActionButton("Show another", onShowAnother, Modifier.offset(x = -DesignSpace.s8))
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoLabel(label, silent.weight(1f))
            TextActionButton("Show another", onShowAnother, Modifier.offset(x = DesignSpace.s8))
        }
    }
}

/** In the picture's place when it is not on the phone and cannot be fetched. */
@Composable
private fun OfflinePicture(line: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalDesignColors.current
    Column(
        modifier = modifier.background(colors.NeutralFill).padding(DesignSpace.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = line,
            // Measured after the button, so that the way out keeps its size when there is little room.
            modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
            style = sansStyle(DesignTypeScale.body, color = colors.TextSubtler).copy(textAlign = TextAlign.Center),
        )
        TextActionButton("Try again", onRetry)
    }
}
