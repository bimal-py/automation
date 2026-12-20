package com.yhh.autopost.feature.post.presentation.viewmodel

import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity

/**
 * Everything the Post screen shows: the form + the current / last run.
 *
 * One-time things (a snackbar message, opening Setup) are also plain fields,
 * as Google's architecture guide recommends: the screen shows them, then tells
 * the ViewModel "done" ([PostViewModel.userMessageShown]) so they are cleared.
 */
data class PostUiState(
    val videoUri: String? = null,
    val videoName: String = "",
    val caption: String = "",
    val hashtags: String = "",
    val platforms: Set<PlatformId> = PlatformId.entries.toSet(),
    /** false = dry run (stops before the Post button). */
    val live: Boolean = false,
    /** The "Really post publicly?" dialog is open. */
    val confirmLive: Boolean = false,
    /** The accessibility service is running. */
    val accessibilityOn: Boolean = false,
    val run: PostRunStateEntity = PostRunStateEntity(),
    /** Snackbar text to show once. */
    val userMessage: String? = null,
    /** Navigate to Setup once. */
    val openSetup: Boolean = false,
) {
    val canStart: Boolean get() = videoUri != null && platforms.isNotEmpty() && !run.isRunning

    /** "test, travel" or "#test #travel" → [test, travel]. */
    val hashtagList: List<String>
        get() = hashtags.split(Regex("[\\s,]+")).map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }
}
