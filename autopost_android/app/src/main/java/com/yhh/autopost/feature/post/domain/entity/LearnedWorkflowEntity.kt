package com.yhh.autopost.feature.post.domain.entity

/** Everything AutoPost learned on this phone, as Setup shows it. */
data class LearnedMemoryEntity(
    val workflows: List<LearnedWorkflowEntity> = emptyList(),
    val answers: List<LearnedAnswerEntity> = emptyList(),
    val taught: List<TaughtTapEntity> = emptyList(),
) {
    /** Apps with anything learned, in the usual order. */
    val platforms: List<PlatformId>
        get() = PlatformId.entries.filter { p ->
            workflows.any { it.platform == p } || answers.any { it.platform == p } || taught.any { it.platform == p }
        }

    val isEmpty: Boolean get() = platforms.isEmpty()
}

/** The path an app took the last time posting worked. */
data class LearnedWorkflowEntity(
    val platform: PlatformId,
    /** "photo", "photos", "video", "videos" or "mixed" (older runs: "video" / "photos"). */
    val kind: String,
    val appVersion: String,
    val updatedAt: Long,
    val successes: Int,
    val steps: List<LearnedStepEntity>,
    /** The path before the app last changed it (empty if it never changed). */
    val previousSteps: List<LearnedStepEntity>,
    val changedAt: Long?,
)

data class LearnedStepEntity(val screen: String, val action: String, val label: String) {
    /** "Video", "Next", "caption", "settings", "Post". */
    val short: String get() = if (action == "caption" || action == "settings") action else label
}

/** A question the app asked after Post, and the answer that got the post through. */
data class LearnedAnswerEntity(
    val platform: PlatformId,
    val question: String,
    val button: String,
    val learnedAt: Long,
    val used: Int,
)

/** A button learned for a screen AutoPost did not know: shown by the person, or worked out by AutoPost. */
data class TaughtTapEntity(
    val platform: PlatformId,
    val screen: String,
    val label: String,
    val learnedAt: Long,
    /** It is the final Post button under a new name. */
    val isPost: Boolean = false,
    /** AutoPost worked it out by itself (the person didn't show it). */
    val byAutoPost: Boolean = false,
)
