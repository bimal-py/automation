package com.yhh.autopost.feature.post.data.mapper

import com.yhh.autopost.feature.post.data.model.PostJobModel
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import javax.inject.Inject

class PostJobMapper @Inject constructor() {
    fun toModel(e: PostJobEntity) = PostJobModel(
        videoUri = e.videoUri,
        caption = e.caption,
        hashtags = e.hashtags,
        platforms = e.platforms.map { it.key },
        live = e.live,
        timeoutSeconds = e.timeoutSeconds,
        postWaitSeconds = e.postWaitSeconds,
        gapSeconds = e.gapSeconds,
    )

    fun toEntity(m: PostJobModel) = PostJobEntity(
        videoUri = m.videoUri,
        caption = m.caption,
        hashtags = m.hashtags,
        platforms = m.platforms.mapNotNull { key -> PlatformId.entries.firstOrNull { it.key == key } },
        live = m.live,
        timeoutSeconds = m.timeoutSeconds,
        postWaitSeconds = m.postWaitSeconds,
        gapSeconds = m.gapSeconds,
    )
}
