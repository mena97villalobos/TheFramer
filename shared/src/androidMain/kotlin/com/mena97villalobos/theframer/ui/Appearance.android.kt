package com.mena97villalobos.theframer.ui

import android.app.UiModeManager
import android.content.Context
import com.mena97villalobos.theframer.core.AndroidAppContext

private const val PREFS_NAME = "theframer-appearance"
private const val KEY_MODE = "theme_mode"

/**
 * The choice in private SharedPreferences, and in the system's per-app night mode: Android keeps that one across
 * launches, so the launch window and the status-bar icons follow the choice before Compose draws, and the app's
 * configuration reports it, which recomposes the theme. Android has no getter for it, hence the preference.
 */
private class AndroidAppearanceStore(private val context: Context) : AppearanceStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): ThemeMode {
        val stored = prefs.getString(KEY_MODE, null) ?: return ThemeMode.System
        // On a new phone the preference comes back from the backup and the system's own copy does not.
        return ThemeMode.fromStored(stored).also(::tellSystem)
    }

    override fun save(mode: ThemeMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        tellSystem(mode)
    }

    private fun tellSystem(mode: ThemeMode) {
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (mode) {
                ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }
}

internal actual fun createAppearanceStore(): AppearanceStore = AndroidAppearanceStore(AndroidAppContext.get())
