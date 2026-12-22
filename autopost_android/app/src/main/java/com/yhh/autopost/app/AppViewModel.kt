package com.yhh.autopost.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.settings.domain.entity.AppSettingsEntity
import com.yhh.autopost.feature.settings.domain.usecase.WatchAppSettingsUseCase
import com.yhh.autopost.feature.setup.domain.usecase.WatchAccessibilityUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** App shell state: the theme, and the red dot on Setup in the bottom bar. */
@HiltViewModel
class AppViewModel @Inject constructor(
    watchAccessibility: WatchAccessibilityUseCase,
    watchSettings: WatchAppSettingsUseCase,
) : ViewModel() {
    /** null for the first frame, until the saved theme is read (avoids a light → dark flash). */
    val settings: StateFlow<AppSettingsEntity?> = watchSettings(NoParams)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** null = not known yet (no dot until we know). */
    val accessibilityOn: StateFlow<Boolean?> = watchAccessibility(NoParams)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
