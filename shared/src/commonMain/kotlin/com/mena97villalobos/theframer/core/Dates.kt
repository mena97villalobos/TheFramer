package com.mena97villalobos.theframer.core

/** Today in the phone's time zone, in days since 1970-01-01. */
internal expect fun localEpochDay(): Long

/** The moment [millis] after 1970 as a short date and time, written the way the phone's language does. */
internal expect fun formatDateTime(millis: Long): String
