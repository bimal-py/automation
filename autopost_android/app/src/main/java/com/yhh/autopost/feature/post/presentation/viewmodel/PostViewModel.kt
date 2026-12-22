package com.yhh.autopost.feature.post.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yhh.autopost.core.error.AppErrorHandler
import com.yhh.autopost.core.usecase.NoParams
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostDraftEntity
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostMediaEntity
import com.yhh.autopost.feature.post.domain.entity.PostSettingsEntity
import com.yhh.autopost.feature.post.domain.usecase.ClearPostRunUseCase
import com.yhh.autopost.feature.post.domain.usecase.GetPostSettingsUseCase
import com.yhh.autopost.feature.post.domain.usecase.SavePostSettingsUseCase
import com.yhh.autopost.feature.post.domain.usecase.SavePostSettingsUseCaseParams
import com.yhh.autopost.feature.post.domain.usecase.StartPostUseCase
import com.yhh.autopost.feature.post.domain.usecase.StartPostUseCaseParams
import com.yhh.autopost.feature.post.domain.usecase.StopPostUseCase
import com.yhh.autopost.feature.post.domain.usecase.WatchPlatformConfigUseCase
import com.yhh.autopost.feature.post.domain.usecase.WatchPostDraftUseCase
import com.yhh.autopost.feature.post.domain.usecase.WatchPostRunUseCase
import com.yhh.autopost.feature.setup.domain.entity.RunReadinessEntity
import com.yhh.autopost.feature.setup.domain.usecase.CheckRunReadinessUseCase
import com.yhh.autopost.feature.setup.domain.usecase.CheckRunReadinessUseCaseParams
import com.yhh.autopost.feature.setup.domain.usecase.WatchAccessibilityUseCase
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.usecase.GetMediaInfoUseCase
import com.yhh.autopost.feature.media.domain.usecase.GetMediaInfoUseCaseParams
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
 * the screen still shows the run. Ticked apps and per-app settings are saved,
 * so they are still there next time.
 */
@HiltViewModel
class PostViewModel @Inject constructor(
    watchRun: WatchPostRunUseCase,
    watchAccessibility: WatchAccessibilityUseCase,
    watchConfig: WatchPlatformConfigUseCase,
    private val startPost: StartPostUseCase,
    private val stopPost: StopPostUseCase,
    private val clearRun: ClearPostRunUseCase,
    private val getMediaInfo: GetMediaInfoUseCase,
    private val checkReadiness: CheckRunReadinessUseCase,
    private val getSettings: GetPostSettingsUseCase,
    private val saveSettings: SavePostSettingsUseCase,
    watchDraft: WatchPostDraftUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostUiState())
    val uiState: StateFlow<PostUiState> = _uiState.asStateFlow()

    init {
        watchRun(NoParams).onEach { run -> _uiState.update { it.copy(run = run) } }.launchIn(viewModelScope)
        watchAccessibility(NoParams).onEach { on -> _uiState.update { it.copy(accessibilityOn = on) } }
            .launchIn(viewModelScope)
        watchConfig(NoParams).onEach { c -> _uiState.update { it.copy(config = c) } }.launchIn(viewModelScope)
        viewModelScope.launch {
            val saved = getSettings(NoParams)
            _uiState.update { it.copy(platforms = saved.platforms, optionValues = saved.options) }
        }
        refreshApps()
        watchDraft(NoParams).onEach(::applyDraft).launchIn(viewModelScope)
    }

    /** "Post again" from History: fill the form with that run (always as a dry run, to be safe). */
    private fun applyDraft(d: PostDraftEntity) {
        _uiState.update {
            it.copy(
                media = d.media.map { m -> DeviceMediaEntity(uri = m.uri, name = m.name, isVideo = m.isVideo) },
                caption = d.caption,
                hashtags = d.hashtags.joinToString(" ") { tag -> "#$tag" },
                platforms = d.platforms,
                optionValues = it.optionValues + d.options,
                captionOverrides = d.captionOverrides,
                live = false,
                userMessage = when {
                    d.media.isEmpty() && d.droppedMedia > 0 ->
                        "Filled in from that run. Choose the photos / videos again: they came from Files and can't be reused."
                    d.droppedMedia > 0 ->
                        "Filled in from that run. ${d.droppedMedia} item(s) came from Files and can't be reused: add them again."
                    else -> "Filled in from that run. Check it, then start."
                },
            )
        }
        persist()
    }

    /** Empties the form (photos / videos, caption, hashtags, per-app captions). Ticked apps and settings stay. */
    fun onClearForm() = _uiState.update {
        it.copy(media = emptyList(), caption = "", hashtags = "", captionOverrides = emptyMap(), live = false)
    }

    /**
     * The screen is back in front (from Android's Settings, or after installing
     * an app): check the apps again, and if the "Can't start yet" popup is open,
     * check its problems again so fixed ones disappear by themselves.
     */
    fun onResume() {
        refreshApps()
        if (_uiState.value.startProblem == null) return
        viewModelScope.launch {
            val readiness = checkReadiness(CheckRunReadinessUseCaseParams(_uiState.value.platforms))
            _uiState.update {
                if (readiness.canRun) {
                    it.copy(startProblem = null, userMessage = "All set. Tap Start again.")
                } else {
                    it.copy(startProblem = readiness.toProblem(it.platforms.size))
                }
            }
        }
    }

    private fun refreshApps() {
        viewModelScope.launch {
            val readiness = checkReadiness(CheckRunReadinessUseCaseParams(PlatformId.entries))
            _uiState.update { it.copy(notInstalled = readiness.missingApps.toSet()) }
        }
    }

    private fun RunReadinessEntity.toProblem(chosenApps: Int): StartProblem {
        val fixTitles = setupProblems.map { it.title }.toSet()
        val notes = blockers.filter { it !in fixTitles } + listOfNotNull(
            "Install the app and log in once, or tick another app.".takeIf {
                missingApps.isNotEmpty() && missingApps.size == chosenApps
            },
        )
        return StartProblem(fixes = setupProblems, notes = notes)
    }

    /** "Done" in the grid: the whole selection, in the order it was tapped (gallery files: no copy). */
    fun onMediaChosen(items: List<DeviceMediaEntity>) {
        val s = _uiState.value
        val unique = items.distinctBy { m -> m.uri }
        if (unique.size > s.maxMedia) showMessage(tooMany(s))
        _uiState.update { it.copy(media = unique.take(it.maxMedia)) }
    }

    /** "At most 20 items: Instagram takes at most 20 in one post." */
    private fun tooMany(s: PostUiState) =
        "At most ${s.maxMedia} items" + (s.mediaLimitNote?.let { ": $it." } ?: " in one post.")

    /** Files from Android's picker ("Files"): added after the ones already chosen. */
    fun onMediaPicked(uris: List<String>) {
        val current = _uiState.value.media.map { it.uri }.toSet()
        val s = _uiState.value
        val added = uris.filter { it !in current }.take((s.maxMedia - current.size).coerceAtLeast(0))
        if (added.size < uris.count { it !in current }) showMessage(tooMany(s))
        if (added.isEmpty()) return
        _uiState.update { s -> s.copy(media = s.media + added.map { DeviceMediaEntity(uri = it, name = "…") }) }
        // Name and type (photo or video) are read in the background.
        viewModelScope.launch {
            added.forEach { uri ->
                val info = runCatching { getMediaInfo(GetMediaInfoUseCaseParams(uri)) }.getOrNull() ?: return@forEach
                _uiState.update { s -> s.copy(media = s.media.map { if (it.uri == uri) info else it }) }
            }
        }
    }

    fun onMediaRemove(uri: String) = _uiState.update { s -> s.copy(media = s.media.filterNot { it.uri == uri }) }

    /** Moves an item one place earlier (-1) or later (+1): the order is the carousel's order. */
    fun onMediaMove(uri: String, by: Int) = _uiState.update { s ->
        val from = s.media.indexOfFirst { it.uri == uri }
        val to = from + by
        if (from < 0 || to !in s.media.indices) return@update s
        s.copy(media = s.media.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun onCaptionChange(value: String) = _uiState.update { it.copy(caption = value) }
    fun onHashtagsChange(value: String) = _uiState.update { it.copy(hashtags = value) }
    fun onLiveChange(value: Boolean) = _uiState.update { it.copy(live = value) }

    fun onPlatformToggle(id: PlatformId) {
        _uiState.update { it.copy(platforms = if (id in it.platforms) it.platforms - id else it.platforms + id) }
        persist()
    }

    /** A setting in an app's Customize popup; null = leave the app's default. */
    fun onOptionChange(platform: PlatformId, optionId: String, value: String?) {
        _uiState.update { s ->
            val current = s.optionValues[platform].orEmpty()
            val next = if (value == null) current - optionId else current + (optionId to value)
            s.copy(optionValues = s.optionValues + (platform to next))
        }
        persist()
    }

    fun onCaptionOverrideChange(platform: PlatformId, text: String) =
        _uiState.update { it.copy(captionOverrides = it.captionOverrides + (platform to text)) }

    /** "Reset" in the Customize popup: back to the app's defaults and the main caption. */
    fun onResetPlatform(platform: PlatformId) {
        _uiState.update { it.copy(optionValues = it.optionValues - platform, captionOverrides = it.captionOverrides - platform) }
        persist()
    }

    /**
     * "Start" pressed. First the form, then every permission / setting is
     * checked again (pre-flight), then a live run asks for confirmation.
     * A problem opens a popup that says what is wrong; it only offers Setup
     * when Setup can fix it (an app that isn't installed can't be fixed there).
     */
    fun onStart() {
        val s = _uiState.value
        when {
            s.media.isEmpty() -> return showMessage("Choose photos or videos first.")
            s.platforms.isEmpty() -> return showMessage("Tick at least one app.")
            s.usablePlatforms.isEmpty() -> return showMessage(
                "None of the ticked apps can take ${s.mediaSummary}. Change the selection or tick another app.",
            )
            s.run.isRunning -> return showMessage("A run is already going on.")
        }
        viewModelScope.launch {
            val readiness = checkReadiness(CheckRunReadinessUseCaseParams(s.platforms))
            _uiState.update { it.copy(notInstalled = it.notInstalled + readiness.missingApps) }
            if (!readiness.canRun) {
                _uiState.update { it.copy(startProblem = readiness.toProblem(s.platforms.size)) }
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
    fun startProblemClosed() = _uiState.update { it.copy(startProblem = null) }

    private fun showMessage(text: String) = _uiState.update { it.copy(userMessage = text) }

    private fun persist() {
        val s = _uiState.value
        viewModelScope.launch {
            saveSettings(SavePostSettingsUseCaseParams(PostSettingsEntity(s.platforms, s.optionValues)))
        }
    }

    private fun launchRun() {
        val s = _uiState.value
        if (s.media.isEmpty()) return
        // Only apps that can take these items, in the fixed order TikTok → Instagram → Facebook.
        val platforms = s.usablePlatforms
        val left = PlatformId.entries.filter { it in s.platforms && it !in platforms }
        if (left.isNotEmpty()) {
            showMessage(left.joinToString("; ") { "${it.label} skipped: ${s.mediaProblem(it)}" })
        }
        val job = PostJobEntity(
            media = s.media.map { PostMediaEntity(it.uri, it.name, it.isVideo) },
            caption = s.caption,
            hashtags = s.hashtagList,
            platforms = platforms,
            live = s.live,
            options = platforms.associateWith { s.activeOptions(it) }.filterValues { it.isNotEmpty() },
            captionOverrides = platforms.mapNotNull { p -> s.captionOverrides[p]?.takeIf { it.isNotBlank() }?.let { p to it } }
                .toMap(),
        )
        viewModelScope.launch {
            runCatching { startPost(StartPostUseCaseParams(job)) }
                .onFailure { showMessage(AppErrorHandler.getErrorMessage(it)) }
        }
    }
}
