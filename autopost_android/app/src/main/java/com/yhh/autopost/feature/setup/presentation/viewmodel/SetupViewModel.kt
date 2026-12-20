package com.yhh.autopost.feature.setup.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.setup.domain.usecase.GetSetupChecksUseCase
import com.yhh.autopost.feature.setup.domain.usecase.WatchAccessibilityUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The setup checklist (the Mac tool's `doctor`). */
@HiltViewModel
class SetupViewModel @Inject constructor(
    private val getChecks: GetSetupChecksUseCase,
    watchAccessibility: WatchAccessibilityUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    init {
        // Switching the service on in Settings updates the list by itself
        // (this also runs once right away, which is the first load).
        watchAccessibility(NoParams).onEach { refresh() }.launchIn(viewModelScope)
    }

    /** Called again when you come back from Android's Settings. */
    fun refresh() {
        viewModelScope.launch {
            val checks = getChecks(NoParams)
            _uiState.update { it.copy(isLoading = false, checks = checks) }
        }
    }
}
