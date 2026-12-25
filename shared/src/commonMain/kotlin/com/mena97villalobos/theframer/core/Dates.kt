package com.mena97villalobos.theframer.core

/** Today in the phone's time zone, in days since 1970-01-01. */
internal expect fun localEpochDay(): Long

/*
 * The app's one way to write a date: short, in the order of the phone's language and on the clock the phone is set to,
 * with the year only when it is not this one. "Dec 25, 5:20 AM" on one phone is "25 dic, 5:20" on another.
 */

/** The moment [millis] after 1970, as a day and a time. */
internal expect fun formatDateTime(millis: Long): String

/** A day; null when there is no such day. */
internal expect fun formatDay(year: Int, month: Int, day: Int): String?
