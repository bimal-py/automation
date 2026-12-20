package com.yhh.autopost.feature.setup.domain.repository

import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity
import kotlinx.coroutines.flow.Flow

interface SetupRepository {
    suspend fun checks(): List<SetupCheckEntity>

    /** Emits whenever the accessibility service connects or disconnects. */
    fun watchAccessibility(): Flow<Boolean>
}
