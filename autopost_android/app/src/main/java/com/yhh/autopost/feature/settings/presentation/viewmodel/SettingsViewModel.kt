package com.yhh.autopost.feature.settings.presentation.viewmodel

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.settings.domain.entity.AppSettingsEntity
import com.yhh.autopost.feature.settings.domain.entity.ThemeMode
import com.yhh.autopost.feature.settings.domain.usecase.SetThemeModeUseCase
import com.yhh.autopost.feature.settings.domain.usecase.SetThemeModeUseCaseParams
import com.yhh.autopost.feature.settings.domain.usecase.SetWallpaperColorsUseCase
import com.yhh.autopost.feature.settings.domain.usecase.SetWallpaperColorsUseCaseParams
import com.yhh.autopost.feature.settings.domain.usecase.WatchAppSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettingsEntity = AppSettingsEntity(),
    /** Wallpaper colours need Android 12+. */
    val wallpaperColorsAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
)

/** The settings drawer: theme and wallpaper colours. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    watchSettings: WatchAppSettingsUseCase,
    private val setThemeMode: SetThemeModeUseCase,
    private val setWallpaperColors: SetWallpaperColorsUseCase,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = watchSettings(NoParams)
        .map { SettingsUiState(settings = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onThemeModeChange(mode: ThemeMode) {
        viewModelScope.launch { setThemeMode(SetThemeModeUseCaseParams(mode)) }
    }

    fun onWallpaperColorsChange(on: Boolean) {
        viewModelScope.launch { setWallpaperColors(SetWallpaperColorsUseCaseParams(on)) }
    }
}
