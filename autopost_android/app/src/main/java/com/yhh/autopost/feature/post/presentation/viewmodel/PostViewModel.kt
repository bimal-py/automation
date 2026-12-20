package com.yhh.autopost.feature.post.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.error.AppErrorHandler
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.usecase.ClearPostRunUseCase
import com.yhh.autopost.feature.post.domain.usecase.StartPostUseCase
import com.yhh.autopost.feature.post.domain.usecase.StartPostUseCaseParams
import com.yhh.autopost.feature.post.domain.usecase.StopPostUseCase
import com.yhh.autopost.feature.post.domain.usecase.WatchPostRunUseCase
import com.yhh.autopost.feature.setup.domain.usecase.CheckRunReadinessUseCase
import com.yhh.autopost.feature.setup.domain.usecase.CheckRunReadinessUseCaseParams
import com.yhh.autopost.feature.setup.domain.usecase.WatchAccessibilityUseCase
import com.yhh.autopost.feature.video.domain.usecase.GetVideoNameUseCase
import com.yhh.autopost.feature.video.domain.usecase.GetVideoNameUseCaseParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Post screen's ViewModel (Android's standard state holder: ViewModel +
 * StateFlow). The form lives here; the run itself lives in the foreground
 * service and arrives through [WatchPostRunUseCase], so closing and reopening
 * the screen still shows the run.
 */
@HiltViewModel
class PostViewModel @Inject constructor(
    watchRun: WatchPostRunUseCase,
    watchAccessibility: WatchAccessibilityUseCase,
    private val startPost: StartPostUseCase,
    private val stopPost: StopPostUseCase,
    private val clearRun: ClearPostRunUseCase,
    private val getVideoName: GetVideoNameUseCase,
    private val checkReadiness: CheckRunReadinessUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostUiState())
    val uiState: StateFlow<PostUiState> = _uiState.asStateFlow()

    init {
        watchRun(NoParams).onEach { run -> _uiState.update { it.copy(run = run) } }.launchIn(viewModelScope)
        watchAccessibility(NoParams).onEach { on -> _uiState.update { it.copy(accessibilityOn = on) } }
            .launchIn(viewModelScope)
    }

    fun onVideoPicked(uri: String) {
        _uiState.update { it.copy(videoUri = uri, videoName = "…") }
        viewModelScope.launch {
            val name = getVideoName(GetVideoNameUseCaseParams(uri))
            _uiState.update { it.copy(videoName = name) }
        }
    }

    fun onCaptionChange(value: String) = _uiState.update { it.copy(caption = value) }
    fun onHashtagsChange(value: String) = _uiState.update { it.copy(hashtags = value) }
    fun onLiveChange(value: Boolean) = _uiState.update { it.copy(live = value) }

    fun onPlatformToggle(id: PlatformId) = _uiState.update {
        it.copy(platforms = if (id in it.platforms) it.platforms - id else it.platforms + id)
    }

    /**
     * "Start" pressed. First the form, then every permission / setting is
     * checked again (pre-flight), then a live run asks for confirmation.
     */
    fun onStart() {
        val s = _uiState.value
        when {
            s.videoUri == null -> return showMessage("Pick a video first.")
            s.platforms.isEmpty() -> return showMessage("Choose at least one app.")
            s.run.isRunning -> return showMessage("A run is already going on.")
        }
        viewModelScope.launch {
            val readiness = checkReadiness(CheckRunReadinessUseCaseParams(s.platforms))
            if (!readiness.canRun) {
                _uiState.update {
                    it.copy(userMessage = "Fix first: ${readiness.blockers.joinToString("; ")}", openSetup = true)
                }
                return@launch
            }
            if (readiness.warnings.isNotEmpty()) showMessage(readiness.warnings.joinToString("; "))
            if (s.live) _uiState.update { it.copy(confirmLive = true) } else launchRun()
        }
    }

    fun onConfirmLive(yes: Boolean) {
        _uiState.update { it.copy(confirmLive = false) }
        if (yes) launchRun()
    }

    fun onStop() {
        viewModelScope.launch { stopPost(NoParams) }
    }

    /** Back to the form after looking at the results. */
    fun onNewRun() {
        viewModelScope.launch { clearRun(NoParams) }
    }

    fun userMessageShown() = _uiState.update { it.copy(userMessage = null) }
    fun setupOpened() = _uiState.update { it.copy(openSetup = false) }

    private fun showMessage(text: String) = _uiState.update { it.copy(userMessage = text) }

    private fun launchRun() {
        val s = _uiState.value
        val videoUri = s.videoUri ?: return
        val job = PostJobEntity(
            videoUri = videoUri,
            caption = s.caption,
            hashtags = s.hashtagList,
            // Keep the fixed order TikTok → Instagram → Facebook.
            platforms = PlatformId.entries.filter { it in s.platforms },
            live = s.live,
        )
        viewModelScope.launch {
            runCatching { startPost(StartPostUseCaseParams(job)) }
                .onFailure { showMessage(AppErrorHandler.getErrorMessage(it)) }
        }
    }
}
