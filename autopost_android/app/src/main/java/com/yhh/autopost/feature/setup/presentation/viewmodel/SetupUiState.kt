package com.yhh.autopost.feature.setup.presentation.viewmodel

import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity

data class SetupUiState(
    val isLoading: Boolean = true,
    val checks: List<SetupCheckEntity> = emptyList(),
) {
    /** Everything required is ok: posting may start. */
    val isReady: Boolean get() = checks.isNotEmpty() && checks.filter { it.required }.all { it.ok }
}
