package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mena97villalobos.designsystem.chip.StatusChip
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.settings.SettingsRow
import com.mena97villalobos.designsystem.theme.StatusTone
import com.mena97villalobos.theframer.core.OnForeground
import com.mena97villalobos.theframer.tv.TvLink
import com.mena97villalobos.theframer.tv.TvLinkStatus
import com.mena97villalobos.theframer.tv.TvPresence

/** What is behind the row: it is the only way to the pictures on the TV. */
private const val BEHIND_IT = "Its pictures and slideshow"

/** What the row about the TV says. [busy] is what a screen reader hears for the spinner, null without one. */
internal data class TvRowWords(
    val title: String,
    val support: String = BEHIND_IT,
    val chip: TvRowChip? = null,
    val busy: String? = null,
)

/** The one word on the TV's state. */
internal enum class TvRowChip(val label: String, val tone: StatusTone) {
    Ready("Ready", StatusTone.Ok),
    NotFound("Not found", StatusTone.Warn),
}

internal fun TvLinkStatus.rowWords(): TvRowWords = when (this) {
    TvLinkStatus.None -> TvRowWords("Connect your TV", "Needed once, before the first picture.")

    is TvLinkStatus.Ready -> TvRowWords(name, chip = TvRowChip.Ready)

    is TvLinkStatus.Connecting ->
        TvRowWords(name, support = if (needsAllow) "Press Allow on the TV" else BEHIND_IT, busy = "Connecting")

    is TvLinkStatus.Away -> when (presence) {
        TvPresence.Unknown -> TvRowWords(name)

        TvPresence.Checking -> TvRowWords(name, busy = "Checking")

        // Frames of 2025 are reported to say standby while they show art, and a picture can be sent either way.
        TvPresence.Awake, TvPresence.Asleep -> TvRowWords(name, chip = TvRowChip.Ready)

        TvPresence.NotFound -> TvRowWords(
            title = name,
            support = "Turn it on, or check that the phone is on the same Wi-Fi.",
            chip = TvRowChip.NotFound,
        )
    }
}

/** The TV by its name with how it is right now, looked up each time the row appears; opens the TV's own screen. */
@Composable
internal fun TvRow(tv: TvLink, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val status by tv.status.collectAsState()
    val words = status.rowWords()
    OnForeground { tv.check() }
    SettingsRow(
        title = words.title,
        support = words.support,
        onClick = onOpen,
        onClickLabel = "Open",
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        trailing = {
            words.chip?.let { StatusChip(it.tone, it.label) }
            words.busy?.let { LoadingSpinner(contentDescription = it) }
        },
    )
}
