package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtCategory
import com.mena97villalobos.theframer.tv.protocol.SlideshowStatus
import com.mena97villalobos.theframer.tv.protocol.setSlideshow
import com.mena97villalobos.theframer.tv.protocol.slideshowIntervals
import com.mena97villalobos.theframer.tv.protocol.slideshowStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The TV's slideshow: read what it runs, choose source, interval and order, and apply. */
internal class TvSlideshowController(private val access: TvSessionAccess, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(TvSlideshowState())
    private var loading: Job? = null

    /** The section state. */
    val state: StateFlow<TvSlideshowState> = mutableState.asStateFlow()

    /** Reads the TV's intervals and its current slideshow, and starts the editor from them. */
    fun load() {
        loading?.cancel()
        loading = scope.launch {
            mutableState.update { it.copy(loading = true, notice = null) }
            val result = access.withSession { session, apiVersion ->
                session.slideshowIntervals(apiVersion) to session.slideshowStatus(apiVersion)
            }
            val (intervals, status) = result?.getOrNull() ?: (emptyList<Int>() to null)
            mutableState.update { state ->
                val offered = intervals.ifEmpty { DEFAULT_SLIDESHOW_MINUTES }
                val report = status?.toReport()
                state.copy(
                    loading = false,
                    reported = report,
                    intervals = offered,
                    source = report?.source?.takeIf { it != SlideshowSource.Other } ?: state.source,
                    minutes = report?.minutes?.takeIf { it in offered } ?: nearest(state.minutes, offered),
                    shuffle = report?.shuffle ?: state.shuffle,
                    notice = if (result?.isFailure == true) {
                        TvNotice("The TV did not say what its slideshow is doing.", NoticeTone.Unsure)
                    } else {
                        null
                    },
                )
            }
        }
    }

    /** Forgets everything; the TV went away. */
    fun reset() {
        loading?.cancel()
        mutableState.value = TvSlideshowState()
    }

    /** Chooses which pictures the slideshow goes through, or off. */
    fun chooseSource(source: SlideshowSource) {
        mutableState.update { it.copy(source = source, notice = null) }
    }

    /** Chooses how long each picture stays. */
    fun chooseMinutes(minutes: Int) {
        mutableState.update { it.copy(minutes = minutes, notice = null) }
    }

    /** Shuffled, or in order. */
    fun setShuffle(shuffle: Boolean) {
        mutableState.update { it.copy(shuffle = shuffle, notice = null) }
    }

    /** Sends the choice to the TV, then reads back what the TV reports. */
    fun apply() {
        val choice = mutableState.value
        if (choice.applying) return
        mutableState.update { it.copy(applying = true, notice = null) }
        scope.launch {
            val result = access.withSession { session, apiVersion ->
                val picked = choice.source == SlideshowSource.Picked
                val category = if (picked) ArtCategory.FAVOURITES else ArtCategory.MY_PHOTOS
                val minutes = choice.minutes.takeIf { choice.source != SlideshowSource.Off }
                val answered = session.setSlideshow(apiVersion, minutes, category, choice.shuffle)
                answered to session.slideshowStatus(apiVersion)
            }
            mutableState.update { state ->
                val report = result?.getOrNull()?.second?.toReport()
                state.copy(
                    applying = false,
                    reported = report ?: state.reported,
                    notice = appliedNotice(choice, result),
                )
            }
        }
    }
}

private fun appliedNotice(choice: TvSlideshowState, result: Result<Pair<Boolean, SlideshowStatus?>>?): TvNotice {
    val outcome = result?.getOrNull()
    return when {
        result == null -> TvNotice("Connect to the TV first.", NoticeTone.Failed)
        outcome == null -> TvNotice(result.exceptionOrNull()?.userMessage().orEmpty(), NoticeTone.Failed)
        else -> confirmedNotice(choice, answered = outcome.first, report = outcome.second?.toReport())
    }
}

/** Compares what the TV reports after Apply with what was asked for. */
private fun confirmedNotice(choice: TvSlideshowState, answered: Boolean, report: SlideshowReport?): TvNotice {
    val wanted = SlideshowReport(
        choice.source,
        choice.minutes.takeIf { choice.source != SlideshowSource.Off },
        choice.shuffle,
    )
    return when {
        report != null && report.matches(wanted) -> TvNotice(describe(wanted), NoticeTone.Done)
        report != null -> TvNotice("The TV reports something else: ${describe(report)}", NoticeTone.Unsure)
        answered -> TvNotice("The TV took the setting but did not report it back. Check the TV.", NoticeTone.Unsure)
        else -> TvNotice("The TV did not answer. Check the TV, or try again.", NoticeTone.Unsure)
    }
}

/** Off matches off whatever the rest says; otherwise source, interval and order must all agree. */
private fun SlideshowReport.matches(wanted: SlideshowReport): Boolean =
    if (wanted.source == SlideshowSource.Off) source == SlideshowSource.Off else this == wanted

/** A sentence for what the slideshow does, for the notice under Apply. */
internal fun describe(report: SlideshowReport): String = when (report.source) {
    SlideshowSource.Off -> "The slideshow is off."

    else -> {
        val which = when (report.source) {
            SlideshowSource.Picked -> "your picked pictures"
            SlideshowSource.AllPhotos -> "all of My Photos"
            else -> "a collection set on the TV"
        }
        val order = if (report.shuffle) "shuffled" else "in order"
        "The TV changes picture every ${report.minutes?.let(::minutesLabel) ?: "few minutes"}, through $which, $order."
    }
}

/** "3 minutes", "1 hour", "12 hours", "1 day", "1 week". */
internal fun minutesLabel(minutes: Int): String {
    fun plural(count: Int, unit: String) = if (count == 1) "1 $unit" else "$count ${unit}s"
    return when {
        minutes % MINUTES_PER_WEEK == 0 -> plural(minutes / MINUTES_PER_WEEK, "week")
        minutes % MINUTES_PER_DAY == 0 -> plural(minutes / MINUTES_PER_DAY, "day")
        minutes % MINUTES_PER_HOUR == 0 -> plural(minutes / MINUTES_PER_HOUR, "hour")
        else -> plural(minutes, "minute")
    }
}

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY

private fun SlideshowStatus.toReport(): SlideshowReport = SlideshowReport(
    source = when {
        minutes == null -> SlideshowSource.Off
        categoryId == ArtCategory.FAVOURITES -> SlideshowSource.Picked
        categoryId == null || categoryId == ArtCategory.MY_PHOTOS -> SlideshowSource.AllPhotos
        else -> SlideshowSource.Other
    },
    minutes = minutes,
    shuffle = shuffle,
)

private fun nearest(minutes: Int, offered: List<Int>): Int = offered.minByOrNull {
    kotlin.math.abs(
        it - minutes,
    )
} ?: minutes
