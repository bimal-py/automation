package com.yhh.autopost.feature.settings.domain.repository

import com.yhh.autopost.feature.settings.domain.entity.AppSettingsEntity
import com.yhh.autopost.feature.settings.domain.entity.ThemeMode
import kotlinx.coroutines.flow.Flow

interface AppSettingsRepository {
    fun watch(): Flow<AppSettingsEntity>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setWallpaperColors(on: Boolean)
}
