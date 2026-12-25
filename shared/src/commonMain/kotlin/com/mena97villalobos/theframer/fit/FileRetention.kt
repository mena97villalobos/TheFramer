package com.mena97villalobos.theframer.fit

/** How many exported JPEGs stay in the exports folder; older ones are deleted after each export. */
internal const val EXPORTS_KEPT = 20

/** How long a downloaded painting stays in the cache: 24 hours. */
internal const val DOWNLOAD_MAX_AGE_MILLIS = 24L * 60 * 60 * 1000

/** How old an unfinished export must be to count as abandoned: an hour, when writing one takes seconds. */
internal const val PART_MAX_AGE_MILLIS = 60L * 60 * 1000

/** A file's [name] and last-modified time, for the retention rules. */
internal data class StoredFile(val name: String, val modifiedMillis: Long)

private val NewestFirst = compareByDescending<StoredFile> { it.modifiedMillis }.thenByDescending { it.name }

/** The newest [count] files, newest first (by modified time, then by name). */
internal fun newestFiles(files: List<StoredFile>, count: Int): List<StoredFile> =
    files.sortedWith(NewestFirst).take(count)

/** The files to delete so only the newest [keep] remain (newest by modified time, then by name). */
internal fun filesBeyondNewest(files: List<StoredFile>, keep: Int): List<StoredFile> =
    files.sortedWith(NewestFirst).drop(keep)

/** The files last modified more than [maxAgeMillis] before [nowMillis]. */
internal fun filesOlderThan(files: List<StoredFile>, nowMillis: Long, maxAgeMillis: Long): List<StoredFile> =
    files.filter { nowMillis - it.modifiedMillis > maxAgeMillis }
