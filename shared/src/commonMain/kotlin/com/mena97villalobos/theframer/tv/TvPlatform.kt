package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.core.TextStore
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient

/** Pairing tokens and the last TV used. Tokens are secrets: never log or display them. */
internal interface TvTokenStore {
    /** The token stored for [tvKey] (the TV's REST id, or its address when it has none). */
    fun token(tvKey: String): String?

    /** Stores [token] for [tvKey]. */
    fun saveToken(tvKey: String, token: String)

    /** Removes the token for [tvKey], and the last-TV entry when it points at [host]. */
    fun forget(tvKey: String, host: String)

    /** The last TV connected to, if any. */
    fun lastTv(): RememberedTv?

    /** Remembers [tv] as the last TV connected to. */
    fun rememberTv(tv: RememberedTv)
}

/**
 * The last TV connected to: its address, its token key, whether the developer plain connection was on, and what it
 * calls itself (null until it said so).
 */
internal data class RememberedTv(
    val host: String,
    val plain: Boolean,
    val tvKey: String = host,
    val name: String? = null,
)

/** What the TV screen needs from the platform: networking, discovery, storage, files and the build type. */
internal interface TvPlatform {
    /** True only in debuggable builds; gates the "plain connection (fake TV)" developer toggle. */
    val isDebugBuild: Boolean

    /** Whether the phone lets this app reach the local network right now. Asking for it takes a screen. */
    val localNetworkGranted: Boolean

    /** Token storage. */
    val tokens: TvTokenStore

    /** Where the pictures sent to the TV are noted. */
    val sends: TextStore

    /** A client for the TV; the caller closes it. */
    fun newClient(): FrameTvClient

    /** Searches the local network for Samsung TVs; returns their addresses, de-duplicated. */
    suspend fun discoverHosts(): List<String>

    /** The bytes of the exported JPEG at [path]. */
    suspend fun readImage(path: String): ByteArray

    /** Now, as `yyyy:MM:dd HH:mm:ss` in local time (the EXIF-style date `send_image` expects). */
    fun imageDateNow(): String

    /** A day the way the app writes one; null when there is no such day. */
    fun dayLabel(year: Int, month: Int, day: Int): String?

    /** The exports the app keeps, newest first. */
    suspend fun keptExports(): List<KeptExport>
}

/**
 * One exported JPEG still on the phone; [savedAtLabel] is its save time for display, in local time, and [title] and
 * [artist] the artwork it was made from, null for the user's own photo and for an export nothing is known of, which
 * [hasNote] tells apart.
 */
internal data class KeptExport(
    val path: String,
    val savedAtMillis: Long,
    val savedAtLabel: String = "",
    val title: String? = null,
    val artist: String? = null,
    val hasNote: Boolean = true,
)

/** The platform implementation. */
internal expect fun createTvPlatform(): TvPlatform
