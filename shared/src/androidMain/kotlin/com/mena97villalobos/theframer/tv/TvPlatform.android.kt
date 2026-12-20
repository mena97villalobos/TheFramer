package com.mena97villalobos.theframer.tv

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.fit.EXPORTS_KEPT
import com.mena97villalobos.theframer.fit.EXPORT_DIR
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
        if (prefs.getString(LAST_HOST, null) == host) editor.remove(LAST_HOST).remove(LAST_PLAIN).remove(LAST_KEY)
        editor.apply()
    }

    override fun lastTv(): RememberedTv? = prefs.getString(LAST_HOST, null)?.let { host ->
        RememberedTv(host, prefs.getBoolean(LAST_PLAIN, false), prefs.getString(LAST_KEY, null) ?: host)
    }

    override fun rememberTv(tv: RememberedTv) {
        prefs.edit()
            .putString(LAST_HOST, tv.host)
            .putBoolean(LAST_PLAIN, tv.plain)
            .putString(LAST_KEY, tv.tvKey)
            .apply()
    }
}

private class AndroidTvPlatform(private val context: Context) : TvPlatform {
    override val isDebugBuild: Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override val tokens: TvTokenStore =
        SharedPrefsTokenStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    override fun newClient(): FrameTvClient = createFrameTvClient()

    // Both at once: some home networks pass no SSDP (the owner's did not), while the TV still answers on Bonjour.
    override suspend fun discoverHosts(): List<String> = coroutineScope {
        val mdns = async { discoverSamsungTvsMdns(context) }
        val ssdp = async { discoverSamsungTvs(context) }
        (mdns.await() + ssdp.await()).distinct()
    }

    override suspend fun readImage(path: String): ByteArray = withContext(Dispatchers.IO) { File(path).readBytes() }

    override fun imageDateNow(): String = LocalDateTime.now().format(EXIF_DATE)

    override suspend fun keptExports(): List<KeptExport> = withContext(Dispatchers.IO) {
        File(context.filesDir, EXPORT_DIR).listFiles { file -> file.isFile && file.extension == "jpg" }.orEmpty()
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            .take(EXPORTS_KEPT)
            .map { file ->
                val savedAt = Instant.ofEpochMilli(file.lastModified()).atZone(ZoneId.systemDefault())
                KeptExport(file.absolutePath, file.length(), file.lastModified(), savedAt.format(SAVED_AT))
            }
    }
}

internal actual fun createTvPlatform(): TvPlatform = AndroidTvPlatform(AndroidAppContext.get())
