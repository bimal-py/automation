package com.yhh.autopost.feature.post.domain.repository

import com.yhh.autopost.feature.post.domain.entity.PostSettingsEntity

/** The form choices that are kept between app starts (apps ticked, per-app settings). */
interface PostSettingsRepository {
    suspend fun load(): PostSettingsEntity
    suspend fun save(settings: PostSettingsEntity)
}
