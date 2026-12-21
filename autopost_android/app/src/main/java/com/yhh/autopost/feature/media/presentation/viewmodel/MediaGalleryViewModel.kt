package com.yhh.autopost.feature.media.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.error.AppErrorHandler
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.entity.MediaAccess
import com.yhh.autopost.feature.media.domain.usecase.GetDeviceMediaUseCase
import com.yhh.autopost.feature.media.domain.usecase.GetMediaAccessUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which items the grid shows. */
enum class MediaFilter(val label: String) { ALL("All"), VIDEOS("Videos"), PHOTOS("Photos") }

data class MediaGalleryUiState(
    val isLoading: Boolean = true,
    val access: MediaAccess = MediaAccess.NONE,
    val items: List<DeviceMediaEntity> = emptyList(),
    val filter: MediaFilter = MediaFilter.ALL,
    val error: String? = null,
) {
    val shown: List<DeviceMediaEntity>
        get() = when (filter) {
            MediaFilter.ALL -> items
            MediaFilter.VIDEOS -> items.filter { it.isVideo }
            MediaFilter.PHOTOS -> items.filter { !it.isVideo }
        }
}

/** The phone's photos and videos for the "Choose photos & videos" sheet. */
@HiltViewModel
class MediaGalleryViewModel @Inject constructor(
    private val getAccess: GetMediaAccessUseCase,
    private val getMedia: GetDeviceMediaUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MediaGalleryUiState())
    val uiState: StateFlow<MediaGalleryUiState> = _uiState.asStateFlow()

    /** Called when the sheet opens, after the permission answer, and when coming back from Settings. */
    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val access = getAccess(NoParams)
            runCatching { if (access == MediaAccess.NONE) emptyList() else getMedia(NoParams) }
                .onSuccess { items -> _uiState.update { it.copy(isLoading = false, access = access, items = items) } }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoading = false, access = access, error = AppErrorHandler.getErrorMessage(e)) }
                }
        }
    }

    fun onFilterChange(filter: MediaFilter) = _uiState.update { it.copy(filter = filter) }
}
