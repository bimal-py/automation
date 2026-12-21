package com.yhh.autopost.feature.history.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.history.domain.entity.RunOutcome
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.domain.usecase.ClearHistoryUseCase
import com.yhh.autopost.feature.history.domain.usecase.WatchHistoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HistoryFilter(val label: String) { ALL("All"), LIVE("Posted"), DRY_RUN("Dry runs"), PROBLEMS("Problems") }

data class HistoryUiState(
    val isLoading: Boolean = true,
    val records: List<RunRecordEntity> = emptyList(),
    val filter: HistoryFilter = HistoryFilter.ALL,
    /** The "Delete all history?" dialog is open. */
    val confirmClear: Boolean = false,
) {
    val visible: List<RunRecordEntity>
        get() = records.filter {
            when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.LIVE -> it.live
                HistoryFilter.DRY_RUN -> !it.live
                HistoryFilter.PROBLEMS -> it.outcome in PROBLEM_OUTCOMES
            }
        }

    private companion object {
        val PROBLEM_OUTCOMES = setOf(RunOutcome.FAILED, RunOutcome.PARTIAL, RunOutcome.INTERRUPTED)
    }
}

/** The History tab: every run of the last 30, newest first. */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    watchHistory: WatchHistoryUseCase,
    private val clearHistory: ClearHistoryUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        watchHistory(NoParams).onEach { records -> _uiState.update { it.copy(isLoading = false, records = records) } }
            .launchIn(viewModelScope)
    }

    fun onFilter(filter: HistoryFilter) = _uiState.update { it.copy(filter = filter) }
    fun onAskClear() = _uiState.update { it.copy(confirmClear = true) }

    fun onConfirmClear(yes: Boolean) {
        _uiState.update { it.copy(confirmClear = false) }
        if (yes) viewModelScope.launch { clearHistory(NoParams) }
    }
}
