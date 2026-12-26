package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.TvMat

/** A short result line under a section, and how sure the app is of it. */
internal data class TvNotice(val message: String, val tone: NoticeTone)

/** How a [TvNotice] reads: done, done as far as the app can tell, or failed. */
internal enum class NoticeTone { Done, Unsure, Failed }

/** What My picks are for, said wherever a picture can be put among them. */
internal const val MY_PICKS_SUPPORT = "The slideshow can show only these."

/**
 * One picture in My Photos. [inSlideshow] is true when it is also in the TV's Favourites; [sentOn] is the day it was
 * sent, as the app writes one; [title] and [artist] are known when this app sent it and it came from a museum. [export]
 * is the path of the export it was sent from, when this app did. [mat] is the one the TV itself puts around it.
 */
internal data class TvPicture(
    val contentId: String,
    val inSlideshow: Boolean,
    val sentOn: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val export: String? = null,
    val mat: TvMat? = null,
)

/** What to call this picture: its title, or when it was sent. */
internal val TvPicture.displayTitle: String
    get() = title ?: sentOn?.let { "Picture sent $it" } ?: "Picture on the TV"

/** What a screen reader calls it. Without a title it is told by its [place] in [count], since many share a day. */
internal fun TvPicture.spokenTitle(place: Int, count: Int): String =
    title ?: listOfNotNull("Picture $place of $count", sentOn?.let { "sent $it" }).joinToString(", ")

/** The pictures on the TV. */
internal data class TvLibraryState(
    val listing: LibraryListing = LibraryListing.Idle,
    val selected: Set<String> = emptySet(),
    val busy: Boolean = false,
    val notice: TvNotice? = null,
    /** How much room the TV has left for pictures; null when it does not say. */
    val freeBytes: Long? = null,
    /** The filter this app last put on a picture, by its id: the TV does not tell which one a picture has. */
    val filters: Map<String, String> = emptyMap(),
)

private const val BYTES_PER_MB = 1_000_000L
private const val MB_PER_GB = 1_000L
private const val TENTHS = 10L

/** "820 MB", "3.2 GB". */
internal fun sizeLabel(bytes: Long): String {
    val megabytes = bytes / BYTES_PER_MB
    val tenths = megabytes * TENTHS / MB_PER_GB
    return if (megabytes < MB_PER_GB) "$megabytes MB" else "${tenths / TENTHS}.${tenths % TENTHS} GB"
}

/** The pictures listed, when there is a list. */
internal val TvLibraryState.loaded: LibraryListing.Loaded? get() = listing as? LibraryListing.Loaded

/** The exports that are on the TV, by path: this app sent them and the TV lists them. */
internal val TvLibraryState.exportsOnTv: Set<String>
    get() = loaded?.pictures.orEmpty().mapNotNull { it.export }.toSet()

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

/**
 * The day in the TV's `image_date` ("2026:12:19 12:00:00"), written by [dayLabel]. Null when the TV gave no date or one
 * that is none.
 */
internal fun sentDay(imageDate: String?, dayLabel: (year: Int, month: Int, day: Int) -> String?): String? {
    val match = imageDate?.trim()?.let(IMAGE_DATE::matchEntire) ?: return null
    val (year, month, day) = match.groupValues.drop(1).map { it.toInt() }
    return dayLabel(year, month, day)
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
