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
import kotlin.math.abs

/** The TV's slideshow: read what it runs, choose source, interval and order, and apply. */
internal class TvSlideshowController(private val access: TvSessionAccess, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(TvSlideshowState())
    private var loading: Job? = null
    private var applying: Job? = null

    /** What the TV runs and what is chosen. */
    val state: StateFlow<TvSlideshowState> = mutableState.asStateFlow()

    /** Reads the TV's intervals and its current slideshow. A choice the user is making is left as it is. */
    fun load() {
        loading?.cancel()
        loading = scope.launch {
            mutableState.update { it.copy(loading = true, notice = null) }
            val result = access.withSession {
                it.session.slideshowIntervals(it.apiVersion) to it.session.slideshowStatus(it.apiVersion)
            }
            val (intervals, status) = result?.getOrNull() ?: (emptyList<Int>() to null)
            mutableState.update { it.withReport(status?.toReport(), intervals) }
        }
    }

    /** Forgets everything; the TV was forgotten, or another one took its place. */
    fun reset() {
        loading?.cancel()
        applying?.cancel()
        mutableState.value = TvSlideshowState()
    }

    /** Changes the choice; nothing is sent until [apply]. */
    fun choose(change: (SlideshowChoice) -> SlideshowChoice) = mutableState.update {
        it.copy(choice = change(it.choice), edited = true, notice = null)
    }

    /** Takes the result line away once it was read. */
    fun clearNotice() = mutableState.update { it.copy(notice = null) }

    /** Sends the choice to the TV, then reads back what the TV reports. */
    fun apply() {
        val choice = mutableState.value.choice
        if (mutableState.value.applying) return
        mutableState.update { it.copy(applying = true, notice = null) }
        applying = scope.launch {
            val result = access.withSession { connection ->
                val picked = choice.source == SlideshowSource.Picked
                val category = if (picked) ArtCategory.FAVOURITES else ArtCategory.MY_PHOTOS
                val minutes = choice.minutes.takeIf { choice.source != SlideshowSource.Off }
                val answered =
                    connection.session.setSlideshow(connection.apiVersion, minutes, category, choice.shuffle)
                answered to connection.session.slideshowStatus(connection.apiVersion)
            }
            val report = result?.getOrNull()?.second?.toReport()
            mutableState.update { state ->
                state.copy(
                    applying = false,
                    reported = report ?: state.reported,
                    // Edited again meanwhile, or not taken over by the TV: still to be applied.
                    edited = state.choice != choice || result?.isSuccess != true,
                    notice = appliedNotice(choice, result),
                )
            }
        }
    }
}

/**
 * Whether applying [TvSlideshowState.choice] would change anything. A slideshow this app has no words for can always be
 * replaced by what the form says.
 */
internal val TvSlideshowState.canApply: Boolean
    get() {
        val different = reported?.matches(choice.toReport()) != true
        return !loading && !applying && different && (edited || reported?.source == SlideshowSource.Other)
    }

/** This state after the TV answered. A choice the user has started keeps its values. */
private fun TvSlideshowState.withReport(report: SlideshowReport?, intervals: List<Int>): TvSlideshowState {
    val offered = intervals.ifEmpty { DEFAULT_SLIDESHOW_MINUTES }
    val read = SlideshowChoice(
        source = report?.source?.takeIf { it != SlideshowSource.Other } ?: SlideshowSource.Off,
        minutes = report?.minutes?.takeIf { it in offered } ?: nearest(choice.minutes, offered),
        shuffle = report?.shuffle ?: choice.shuffle,
    )
    return copy(
        loading = false,
        reported = report,
        intervals = offered,
        choice = if (edited) choice.copy(minutes = nearest(choice.minutes, offered)) else read,
    )
}

private fun appliedNotice(choice: SlideshowChoice, result: Result<Pair<Boolean, SlideshowStatus?>>?): TvNotice? {
    val outcome = result?.getOrNull()
    return when {
        // The banner about the dropped connection says it already.
        result == null -> null

        outcome == null -> TvNotice(result.exceptionOrNull()?.userMessage().orEmpty(), NoticeTone.Failed)

        else -> confirmedNotice(choice, answered = outcome.first, report = outcome.second?.toReport())
    }
}

/** Compares what the TV reports after Apply with what was asked for. */
private fun confirmedNotice(choice: SlideshowChoice, answered: Boolean, report: SlideshowReport?): TvNotice = when {
    report != null && report.matches(choice.toReport()) -> TvNotice("Slideshow updated", NoticeTone.Done)
    report != null -> TvNotice("The TV reports something else: ${describe(report)}.", NoticeTone.Unsure)
    answered -> TvNotice("The TV took the setting but did not report it back. Check the TV.", NoticeTone.Unsure)
    else -> TvNotice("The TV did not answer. Check the TV, or try again.", NoticeTone.Unsure)
}

private fun SlideshowChoice.toReport() =
    SlideshowReport(source, minutes.takeIf { source != SlideshowSource.Off }, shuffle)

/** Off matches off whatever the rest says; otherwise source, interval and order must all agree. */
private fun SlideshowReport.matches(wanted: SlideshowReport): Boolean =
    if (wanted.source == SlideshowSource.Off) source == SlideshowSource.Off else this == wanted

/** What the slideshow does, in a few words: "every 15 minutes, shuffled", or "off". */
internal fun describe(report: SlideshowReport): String = if (report.source == SlideshowSource.Off) {
    "off"
} else {
    val which = when (report.source) {
        SlideshowSource.Picked -> ", my picks"
        SlideshowSource.AllPhotos -> ", all pictures"
        else -> ", a collection set on the TV"
    }
    val often = report.minutes?.let { "every ${minutesLabel(it)}" } ?: "on"
    "$often$which, ${if (report.shuffle) "shuffled" else "in order"}"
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

private fun nearest(minutes: Int, offered: List<Int>): Int = offered.minByOrNull { abs(it - minutes) } ?: minutes
