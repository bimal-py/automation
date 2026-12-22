package com.yhh.autopost.feature.post.domain.repository

import com.yhh.autopost.feature.post.domain.entity.LearnedMemoryEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import kotlinx.coroutines.flow.Flow

/** What AutoPost learned from runs that worked (learned/workflows.json). */
interface WorkflowMemoryRepository {
    fun watch(): Flow<LearnedMemoryEntity>

    /** Forget what was learned for [platform] (every kind). */
    fun forget(platform: PlatformId)
}
