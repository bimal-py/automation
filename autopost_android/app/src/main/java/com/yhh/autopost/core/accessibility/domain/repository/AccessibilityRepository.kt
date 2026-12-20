package com.yhh.autopost.core.accessibility.domain.repository

import com.yhh.autopost.core.accessibility.domain.entity.AccessibilityStatusEntity
import kotlinx.coroutines.flow.Flow

interface AccessibilityRepository {
    fun status(): AccessibilityStatusEntity
    fun watchStatus(): Flow<AccessibilityStatusEntity>
}
