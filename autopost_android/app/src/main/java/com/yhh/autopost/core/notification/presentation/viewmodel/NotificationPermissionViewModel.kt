package com.yhh.autopost.core.notification.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.core.notification.domain.usecase.GetNotificationPermissionStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Whether we may show notifications. The system "Allow notifications?" dialog
 * needs an Activity, so the card launches it and then calls [refresh].
 */
@HiltViewModel
class NotificationPermissionViewModel @Inject constructor(
    private val getStatus: GetNotificationPermissionStatusUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationPermissionUiState())
    val uiState: StateFlow<NotificationPermissionUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { _uiState.update { it.copy(status = getStatus(NoParams), isLoaded = true) } }
    }
}
