package com.yhh.autopost.feature.post.domain.entity

data class PostResultEntity(
    val platform: PlatformId,
    val status: PostStatus,
    val detail: String,
    val seconds: Double = 0.0,
    /** PNG of the screen at the end (ready / after posting / where it failed). */
    val screenshotPath: String? = null,
    /** Text list of every element on that screen, to fix selectors. */
    val dumpPath: String? = null,
)

enum class PostStatus(val label: String) {
    POSTED("posted"),
    DRY_RUN("dry run ok"),
    FAILED("failed"),
    SKIPPED("skipped"),
}
