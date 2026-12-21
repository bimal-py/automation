package com.yhh.autopost.feature.history.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.domain.usecase.DeleteRunRecordUseCase
import com.yhh.autopost.feature.history.domain.usecase.GetRunRecordUseCase
import com.yhh.autopost.feature.history.domain.usecase.RunRecordUseCaseParams
import com.yhh.autopost.feature.post.domain.entity.PostDraftEntity
import com.yhh.autopost.feature.post.domain.usecase.SendPostDraftUseCase
import com.yhh.autopost.feature.post.domain.usecase.SendPostDraftUseCaseParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RunDetailUiState(
    val isLoading: Boolean = true,
    val record: RunRecordEntity? = null,
    /** Log filter: true = only steps, successes, warnings and failures (no "·" info lines). */
    val importantOnly: Boolean = true,
    val confirmDelete: Boolean = false,
    /** One-time: go back (after deleting). */
    val close: Boolean = false,
    /** One-time: switch to the Post tab (after "Post again"). */
    val openPost: Boolean = false,
)

/** One run's details. The run id (its folder name) comes from the route: history/{id}. */
@HiltViewModel
class RunDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val getRecord: GetRunRecordUseCase,
    private val deleteRecord: DeleteRunRecordUseCase,
    private val sendDraft: SendPostDraftUseCase,
) : ViewModel() {

    private val id: String = checkNotNull(savedState[ARG_ID])
    private val _uiState = MutableStateFlow(RunDetailUiState())
    val uiState: StateFlow<RunDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val record = getRecord(RunRecordUseCaseParams(id))
            _uiState.update { it.copy(isLoading = false, record = record) }
        }
    }

    fun onToggleImportant() = _uiState.update { it.copy(importantOnly = !it.importantOnly) }
    fun onAskDelete() = _uiState.update { it.copy(confirmDelete = true) }

    fun onConfirmDelete(yes: Boolean) {
        _uiState.update { it.copy(confirmDelete = false) }
        if (!yes) return
        viewModelScope.launch {
            deleteRecord(RunRecordUseCaseParams(id))
            _uiState.update { it.copy(close = true) }
        }
    }

    /** Fills the Post tab with this run (photos / videos, captions, apps, settings). */
    fun onPostAgain() {
        val r = _uiState.value.record ?: return
        // A file from Android's picker can't be opened again later; a gallery file can.
        val reusable = r.media.filter { "/picker" !in it.uri }
        viewModelScope.launch {
            sendDraft(
                SendPostDraftUseCaseParams(
                    PostDraftEntity(
                        media = reusable,
                        droppedMedia = r.media.size - reusable.size,
                        caption = r.caption,
                        hashtags = r.hashtags,
                        platforms = r.platforms.toSet(),
                        options = r.options,
                        captionOverrides = r.captionOverrides,
                    ),
                ),
            )
            _uiState.update { it.copy(openPost = true) }
        }
    }

    fun closeHandled() = _uiState.update { it.copy(close = false) }
    fun openPostHandled() = _uiState.update { it.copy(openPost = false) }

    companion object {
        const val ARG_ID = "id"
    }
}
