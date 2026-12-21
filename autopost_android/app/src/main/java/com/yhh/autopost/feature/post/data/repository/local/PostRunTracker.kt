package com.yhh.autopost.feature.post.data.repository.local

import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PlatformProgressEntity
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.PostStepEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.RunPhase
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.domain.entity.TaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the live [PostRunStateEntity]. The service writes, everyone else reads.
 * A singleton, so the screen sees the run even after it was closed and opened.
 */
@Singleton
class PostRunTracker @Inject constructor() {
    private val _state = MutableStateFlow(PostRunStateEntity())
    val state: StateFlow<PostRunStateEntity> = _state.asStateFlow()

    fun begin(job: PostJobEntity, runDir: String) {
        _state.value = PostRunStateEntity(
            phase = RunPhase.PREPARING_MEDIA,
            live = job.live,
            headline = "Starting",
            platforms = job.platforms.map { PlatformProgressEntity(it) },
            runDir = runDir,
        )
    }

    fun phase(phase: RunPhase) = _state.update { it.copy(phase = phase) }

    fun status(headline: String, detail: String? = null, progress: Float? = null) =
        _state.update { it.copy(headline = headline, detail = detail.orEmpty(), progress = progress) }

    fun media(status: TaskStatus, note: String) = _state.update { it.copy(media = status, mediaNote = note) }

    fun platform(id: PlatformId, status: TaskStatus, note: String = "") = _state.update { s ->
        s.copy(platforms = s.platforms.map { if (it.platform == id) it.copy(status = status, note = note) else it })
    }

    fun step(level: StepLevel, text: String, platform: PlatformId? = null) = _state.update { s ->
        s.copy(steps = (s.steps + PostStepEntity(System.currentTimeMillis(), level, text, platform)).takeLast(MAX_STEPS))
    }

    fun result(result: PostResultEntity) = _state.update { s ->
        val status = when (result.status) {
            PostStatus.POSTED, PostStatus.DRY_RUN -> TaskStatus.DONE
            PostStatus.FAILED -> TaskStatus.FAILED
            PostStatus.SKIPPED -> TaskStatus.SKIPPED
        }
        s.copy(
            results = s.results + result,
            platforms = s.platforms.map {
                if (it.platform == result.platform) it.copy(status = status, note = result.detail) else it
            },
        )
    }

    fun finish(cancelled: Boolean = false, error: String? = null) = _state.update { s ->
        s.copy(
            phase = if (cancelled) RunPhase.CANCELLED else RunPhase.FINISHED,
            headline = when {
                cancelled -> "Stopped"
                error != null -> "Run failed"
                else -> "Done"
            },
            detail = error.orEmpty(),
            progress = null,
            error = error,
            // Anything still waiting / running did not happen.
            platforms = s.platforms.map {
                if (it.status == TaskStatus.WAITING || it.status == TaskStatus.RUNNING) {
                    it.copy(status = TaskStatus.SKIPPED, note = if (cancelled) "stopped" else "not run")
                } else {
                    it
                }
            },
        )
    }

    fun clear() {
        if (!_state.value.isRunning) _state.value = PostRunStateEntity()
    }

    private companion object {
        const val MAX_STEPS = 300
    }
}
