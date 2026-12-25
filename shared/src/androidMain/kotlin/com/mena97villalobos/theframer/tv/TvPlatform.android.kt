package com.mena97villalobos.theframer.tv

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.TextStore
import com.mena97villalobos.theframer.core.createTextStore
import com.mena97villalobos.theframer.core.shownTitle
import com.mena97villalobos.theframer.fit.createExportFiles
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val PREFS_NAME = "theframer_tv"
private const val TOKEN_PREFIX = "token:"
private const val LAST_HOST = "last_host"
private const val LAST_PLAIN = "last_plain"
private const val LAST_KEY = "last_key"
private const val LAST_NAME = "last_name"
private val EXIF_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
private val SAVED_AT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

/** Tokens in private SharedPreferences, keyed by TV id or address. */
internal class SharedPrefsTokenStore(private val prefs: SharedPreferences) : TvTokenStore {
    override fun token(tvKey: String): String? = prefs.getString(TOKEN_PREFIX + tvKey, null)

    override fun saveToken(tvKey: String, token: String) {
        prefs.edit().putString(TOKEN_PREFIX + tvKey, token).apply()
    }

    override fun forget(tvKey: String, host: String) {
        val editor = prefs.edit().remove(TOKEN_PREFIX + tvKey).remove(TOKEN_PREFIX + host)
        if (prefs.getString(LAST_HOST, null) == host) {
            editor.remove(LAST_HOST).remove(LAST_PLAIN).remove(LAST_KEY).remove(LAST_NAME)
        }
        editor.apply()
    }

    override fun lastTv(): RememberedTv? = prefs.getString(LAST_HOST, null)?.let { host ->
        RememberedTv(
            host = host,
            plain = prefs.getBoolean(LAST_PLAIN, false),
            tvKey = prefs.getString(LAST_KEY, null) ?: host,
            name = prefs.getString(LAST_NAME, null),
        )
    }

    override fun rememberTv(tv: RememberedTv) {
        prefs.edit()
            .putString(LAST_HOST, tv.host)
            .putBoolean(LAST_PLAIN, tv.plain)
            .putString(LAST_KEY, tv.tvKey)
            .putString(LAST_NAME, tv.name)
            .apply()
    }
}

private class AndroidTvPlatform(private val context: Context) : TvPlatform {
    override val isDebugBuild: Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override val localNetworkGranted: Boolean get() = context.hasLocalNetworkAccess()

    override val tokens: TvTokenStore =
        SharedPrefsTokenStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    override val sends: TextStore = createTextStore("tv-sends")

    override fun newClient(): FrameTvClient = createFrameTvClient()

    // Both at once: some home networks pass no SSDP (the owner's did not), while the TV still answers on Bonjour.
    override suspend fun discoverHosts(): List<String> =
        searchEach({ discoverSamsungTvsMdns(context) }, { discoverSamsungTvs(context) })

    override suspend fun readImage(path: String): ByteArray = withContext(Dispatchers.IO) { File(path).readBytes() }

    override fun imageDateNow(): String = LocalDateTime.now().format(EXIF_DATE)

    override suspend fun keptExports(): List<KeptExport> = createExportFiles().list().map { export ->
        val savedAt = Instant.ofEpochMilli(export.savedAtMillis).atZone(ZoneId.systemDefault())
        KeptExport(
            path = export.path,
            savedAtMillis = export.savedAtMillis,
            savedAtLabel = savedAt.format(SAVED_AT),
            title = export.credit?.title?.let(::shownTitle),
            artist = export.credit?.artist,
            hasNote = export.hasNote,
        )
    }
}

internal actual fun createTvPlatform(): TvPlatform = AndroidTvPlatform(AndroidAppContext.get())
