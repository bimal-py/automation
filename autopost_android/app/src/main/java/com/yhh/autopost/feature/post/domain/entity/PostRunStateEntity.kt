package com.yhh.autopost.feature.post.domain.entity

/**
 * Everything about the current (or last) run. The foreground service updates
 * it; the screen's loader, the floating pill and the notification all show it.
 */
data class PostRunStateEntity(
    val phase: RunPhase = RunPhase.IDLE,
    val live: Boolean = false,
    /** The thing being done right now, e.g. "TikTok · typing caption". */
    val headline: String = "",
    /** Extra line, e.g. "App says: Checking for copyright issues. Gives up in 92s". */
    val detail: String = "",
    /** 0..1 while converting a video or counting down, else null. */
    val progress: Float? = null,
    /** Preparing the photos and videos. */
    val media: TaskStatus = TaskStatus.WAITING,
    val mediaNote: String = "",
    val platforms: List<PlatformProgressEntity> = emptyList(),
    /** The log, newest last (also written to log.txt). */
    val steps: List<PostStepEntity> = emptyList(),
    val results: List<PostResultEntity> = emptyList(),
    /** Folder with log.txt, screenshots and screen dumps of this run. */
    val runDir: String? = null,
    val error: String? = null,
) {
    val isRunning: Boolean get() = phase == RunPhase.PREPARING_MEDIA || phase == RunPhase.POSTING
    val isFinished: Boolean get() = phase == RunPhase.FINISHED || phase == RunPhase.CANCELLED
}

enum class RunPhase { IDLE, PREPARING_MEDIA, POSTING, FINISHED, CANCELLED }

enum class TaskStatus { WAITING, RUNNING, DONE, FAILED, SKIPPED }

data class PlatformProgressEntity(
    val platform: PlatformId,
    val status: TaskStatus = TaskStatus.WAITING,
    val note: String = "",
)

data class PostStepEntity(
    val timeMillis: Long,
    val level: StepLevel,
    val text: String,
    val platform: PlatformId? = null,
)

/** The Mac tool's ▶ · ✓ ! ✗ symbols. */
enum class StepLevel(val symbol: String) { STEP("▶"), INFO("·"), OK("✓"), WARN("!"), FAIL("✗") }
