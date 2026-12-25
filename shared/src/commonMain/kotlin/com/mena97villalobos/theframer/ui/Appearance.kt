package com.mena97villalobos.theframer.ui

/** Light or dark: following the phone, or the user's own choice. */
enum class ThemeMode {
    System,
    Light,
    Dark,
    ;

    /** Whether to draw dark, given whether the phone is set to dark right now. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }

    companion object {
        /** The mode saved as [name]; anything else, a missing value included, is [System]. */
        fun fromStored(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: System
    }
}

/** Where the chosen [ThemeMode] is kept between launches. */
internal interface AppearanceStore {
    /** The saved mode, or [ThemeMode.System]. A saved one is told to the platform again: call this once, at start. */
    fun load(): ThemeMode

    /** Saves [mode] and tells the platform, so the window and system bars it draws itself match. */
    fun save(mode: ThemeMode)
}

internal expect fun createAppearanceStore(): AppearanceStore
