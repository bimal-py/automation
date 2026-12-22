package com.yhh.autopost.feature.settings.domain.entity

/** Light, dark, or follow the phone. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** App-wide choices from the settings drawer, kept between app starts. */
data class AppSettingsEntity(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Colours from the phone's wallpaper (Android 12+) instead of burgundy. */
    val wallpaperColors: Boolean = false,
)
