package com.yhh.autopost.feature.setup.presentation.viewmodel

import com.yhh.autopost.feature.post.domain.entity.LearnedMemoryEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity

data class SetupUiState(
    val isLoading: Boolean = true,
    val checks: List<SetupCheckEntity> = emptyList(),
    /** platforms.json: built-in or your edited copy. */
    val config: PlatformConfigEntity = PlatformConfigEntity(),
    /** What AutoPost learned from runs that worked. */
    val learned: LearnedMemoryEntity = LearnedMemoryEntity(),
    /** Snackbar text to show once. */
    val userMessage: String? = null,
) {
    /** Everything required is ok: posting may start. */
    val isReady: Boolean get() = checks.isNotEmpty() && checks.filter { it.required }.all { it.ok }
    val okCount: Int get() = checks.count { it.ok }
}
