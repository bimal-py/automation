package com.yhh.autopost.feature.setup.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.error.AppErrorHandler
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.post.domain.entity.ConfigSource
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.usecase.ForgetLearnedWorkflowUseCase
import com.yhh.autopost.feature.post.domain.usecase.ForgetLearnedWorkflowUseCaseParams
import com.yhh.autopost.feature.post.domain.usecase.MakeEditableConfigUseCase
import com.yhh.autopost.feature.post.domain.usecase.WatchLearnedMemoryUseCase
import com.yhh.autopost.feature.post.domain.usecase.ReloadPlatformConfigUseCase
import com.yhh.autopost.feature.post.domain.usecase.ResetPlatformConfigUseCase
import com.yhh.autopost.feature.post.domain.usecase.WatchPlatformConfigUseCase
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

/** The setup checklist (the Mac tool's `doctor`) and the app settings file. */
@HiltViewModel
class SetupViewModel @Inject constructor(
    private val getChecks: GetSetupChecksUseCase,
    watchAccessibility: WatchAccessibilityUseCase,
    watchConfig: WatchPlatformConfigUseCase,
    private val reloadConfig: ReloadPlatformConfigUseCase,
    private val makeEditableConfig: MakeEditableConfigUseCase,
    private val resetConfig: ResetPlatformConfigUseCase,
    watchLearned: WatchLearnedMemoryUseCase,
    private val forgetLearned: ForgetLearnedWorkflowUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    init {
        // Switching the service on in Settings updates the list by itself
        // (this also runs once right away, which is the first load).
        watchAccessibility(NoParams).onEach { refresh() }.launchIn(viewModelScope)
        watchConfig(NoParams).onEach { c -> _uiState.update { it.copy(config = c) } }.launchIn(viewModelScope)
        watchLearned(NoParams).onEach { l -> _uiState.update { it.copy(learned = l) } }.launchIn(viewModelScope)
    }

    /** Called again when you come back from Android's Settings. */
    fun refresh() {
        viewModelScope.launch {
            val checks = getChecks(NoParams)
            _uiState.update { it.copy(isLoading = false, checks = checks) }
        }
    }

    fun onReloadConfig() = configAction {
        val c = reloadConfig(NoParams)
        c.error ?: if (c.source == ConfigSource.EDITED_COPY) "Reloaded your edited file." else "Reloaded the built-in file."
    }

    fun onMakeEditableConfig() = configAction {
        val path = makeEditableConfig(NoParams)
        "Editable copy ready: $path"
    }

    fun onResetConfig() = configAction {
        resetConfig(NoParams)
        "Back to the built-in file."
    }

    fun onForgetLearned(platform: PlatformId) {
        viewModelScope.launch {
            forgetLearned(ForgetLearnedWorkflowUseCaseParams(platform))
            _uiState.update { it.copy(userMessage = "Forgot what AutoPost learned for ${platform.label}.") }
        }
    }

    fun userMessageShown() = _uiState.update { it.copy(userMessage = null) }

    private fun configAction(block: suspend () -> String) {
        viewModelScope.launch {
            val message = runCatching { block() }.getOrElse { AppErrorHandler.getErrorMessage(it) }
            _uiState.update { it.copy(userMessage = message) }
            refresh()
        }
    }
}
