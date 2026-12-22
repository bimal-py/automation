package com.yhh.autopost.feature.settings.data.repository.local

import android.content.Context
import androidx.core.content.edit
import com.yhh.autopost.feature.settings.domain.entity.AppSettingsEntity
import com.yhh.autopost.feature.settings.domain.entity.ThemeMode
import com.yhh.autopost.feature.settings.domain.repository.AppSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps [AppSettingsEntity] in SharedPreferences (like shared_preferences in Flutter). */
@Singleton
class AppSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppSettingsRepository {

    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Read once at start (two small values), so the first screen already has the right theme.
    private val settings = MutableStateFlow(
        AppSettingsEntity(
            themeMode = prefs.getString(KEY_THEME, null)
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: ThemeMode.SYSTEM,
            wallpaperColors = prefs.getBoolean(KEY_WALLPAPER, false),
        ),
    )

    override fun watch(): Flow<AppSettingsEntity> = settings.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        settings.update { it.copy(themeMode = mode) }
        withContext(Dispatchers.IO) { prefs.edit { putString(KEY_THEME, mode.name) } }
    }

    override suspend fun setWallpaperColors(on: Boolean) {
        settings.update { it.copy(wallpaperColors = on) }
        withContext(Dispatchers.IO) { prefs.edit { putBoolean(KEY_WALLPAPER, on) } }
    }

    private companion object {
        const val PREFS = "app_settings"
        const val KEY_THEME = "theme_mode"
        const val KEY_WALLPAPER = "wallpaper_colors"
    }
}
