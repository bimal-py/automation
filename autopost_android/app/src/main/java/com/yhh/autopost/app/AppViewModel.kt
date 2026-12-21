package com.yhh.autopost.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.setup.domain.usecase.WatchAccessibilityUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** App shell state: only what the bottom bar needs (the red dot on Setup). */
@HiltViewModel
class AppViewModel @Inject constructor(
    watchAccessibility: WatchAccessibilityUseCase,
) : ViewModel() {
    /** null = not known yet (no dot until we know). */
    val accessibilityOn: StateFlow<Boolean?> = watchAccessibility(NoParams)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
