package com.mena97villalobos.theframer.tv

/** A short result line under a section, and how sure the app is of it. */
internal data class TvNotice(val message: String, val tone: NoticeTone)

/** How a [TvNotice] reads: done, done as far as the app can tell, or failed. */
internal enum class NoticeTone { Done, Unsure, Failed }

/**
 * One picture in My Photos. [inSlideshow] is true when it is also in the TV's Favourites; [sentOn] is the day it was
 * sent, as "19 December"; [title] and [artist] are known when this app sent it and it came from a museum.
 */
internal data class TvPicture(
    val contentId: String,
    val inSlideshow: Boolean,
    val sentOn: String? = null,
    val title: String? = null,
    val artist: String? = null,
)

/** What to call this picture: its title, or when it was sent. */
internal val TvPicture.displayTitle: String
    get() = title ?: sentOn?.let { "Picture sent $it" } ?: "Picture on the TV"

/** The pictures on the TV. */
internal data class TvLibraryState(
    val listing: LibraryListing = LibraryListing.Idle,
    val selected: Set<String> = emptySet(),
    val busy: Boolean = false,
    val notice: TvNotice? = null,
)

/** The pictures listed, when there is a list. */
internal val TvLibraryState.loaded: LibraryListing.Loaded? get() = listing as? LibraryListing.Loaded

/** Reading My Photos from the TV. */
internal sealed interface LibraryListing {
    /** Not asked yet. */
    data object Idle : LibraryListing

    /** Asking the TV for its list. */
    data object Loading : LibraryListing

    /** The list, newest first, with the thumbnails that arrived so far ([thumbnailsDone] when no more will come). */
    data class Loaded(
        val pictures: List<TvPicture>,
        val thumbnails: Map<String, ByteArray>,
        val thumbnailsDone: Boolean,
    ) : LibraryListing

    /** The TV did not give its list. */
    data class Failed(val message: String) : LibraryListing
}

private val IMAGE_DATE = Regex("""(\d{4}):(\d{2}):(\d{2}) \d{2}:\d{2}:\d{2}""")
private val MONTHS = listOf(
    "January",
    "February",
    "March",
    "April",
    "May",
    "June",
    "July",
    "August",
    "September",
    "October",
    "November",
    "December",
)

/**
 * "19 December" from the TV's `image_date` ("2026:12:19 12:00:00"), with the year when it is not the one in [now], in
 * the same shape. Null when the TV gave no date or one that cannot be read.
 */
internal fun sentDay(imageDate: String?, now: String): String? {
    val match = imageDate?.trim()?.let(IMAGE_DATE::matchEntire) ?: return null
    val (year, month, day) = match.destructured
    val name = MONTHS.getOrNull(month.toInt() - 1)
    val dayOfMonth = "${day.toInt()} $name"
    return if (name == null || now.startsWith(year)) dayOfMonth.takeIf { name != null } else "$dayOfMonth $year"
}

/** Which pictures the slideshow goes through. [Other] is a folder this app does not offer (an Art Store one). */
internal enum class SlideshowSource { Off, AllPhotos, Picked, Other }

/** What the slideshow should do. */
internal data class SlideshowChoice(
    val source: SlideshowSource = SlideshowSource.Off,
    val minutes: Int = DEFAULT_SLIDESHOW_MINUTE,
    val shuffle: Boolean = false,
)

/** The slideshow: what the TV reported, and the [choice] being edited. */
internal data class TvSlideshowState(
    val loading: Boolean = false,
    val reported: SlideshowReport? = null,
    val intervals: List<Int> = DEFAULT_SLIDESHOW_MINUTES,
    val choice: SlideshowChoice = SlideshowChoice(),
    /** Whether the user changed [choice] since it was read from the TV or applied. */
    val edited: Boolean = false,
    val applying: Boolean = false,
    val notice: TvNotice? = null,
)

/** The slideshow as the TV last reported it. */
internal data class SlideshowReport(val source: SlideshowSource, val minutes: Int?, val shuffle: Boolean)

/** Sending several kept exports. */
internal data class TvBatchState(
    val exports: List<KeptExport> = emptyList(),
    val selected: Set<String> = emptySet(),
    val addToSlideshow: Boolean = true,
    val progress: BatchProgress? = null,
    val notice: TvNotice? = null,
)

/** Picture [index] (from 1) of [total] is on its way; [fraction] covers that picture alone. */
internal data class BatchProgress(val index: Int, val total: Int, val fraction: Float?) {
    /** "Sending 2 of 5". */
    val line: String get() = "Sending $index of $total"
}

private const val THREE_MINUTES = 3
private const val QUARTER_HOUR = 15
private const val HOUR = 60
private const val HALF_DAY = 12 * HOUR
private const val DAY = 24 * HOUR
private const val WEEK = 7 * DAY

/** The intervals offered when the TV does not list its own (art API 6 is the first that does). */
internal val DEFAULT_SLIDESHOW_MINUTES = listOf(THREE_MINUTES, QUARTER_HOUR, HOUR, HALF_DAY, DAY, WEEK)

/** The interval chosen until the user picks one. */
internal const val DEFAULT_SLIDESHOW_MINUTE = QUARTER_HOUR
