package com.mena97villalobos.theframer.core

import android.text.format.DateUtils
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

// Neither with nor without the year: DateUtils then adds it only when it is not this one.
private const val SHORT_DAY = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
private const val NOON = 12

internal actual fun localEpochDay(): Long = LocalDate.now().toEpochDay()

internal actual fun formatDateTime(millis: Long): String =
    DateUtils.formatDateTime(AndroidAppContext.get(), millis, SHORT_DAY or DateUtils.FORMAT_SHOW_TIME)

internal actual fun formatDay(year: Int, month: Int, day: Int): String? = try {
    // Noon, since some time zones skip midnight when their clocks change.
    val noon = LocalDate.of(year, month, day).atTime(NOON, 0).atZone(ZoneId.systemDefault())
    DateUtils.formatDateTime(AndroidAppContext.get(), noon.toInstant().toEpochMilli(), SHORT_DAY)
} catch (_: DateTimeException) {
    null
}
