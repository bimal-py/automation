package com.yhh.autopost.feature.post.domain.entity

/** The path an app took the last time posting worked, as Setup shows it. */
data class LearnedWorkflowEntity(
    val platform: PlatformId,
    /** "video" or "photos". */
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
