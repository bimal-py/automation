package com.yhh.autopost.feature.post.data.mapper

import com.yhh.autopost.feature.post.data.model.PostJobModel
import com.yhh.autopost.feature.post.data.model.PostMediaModel
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostMediaEntity
import javax.inject.Inject

class PostJobMapper @Inject constructor() {
    fun toModel(e: PostJobEntity) = PostJobModel(
        media = e.media.map { PostMediaModel(it.uri, it.name, it.isVideo) },
        caption = e.caption,
        hashtags = e.hashtags,
        platforms = e.platforms.map { it.key },
        live = e.live,
        timeoutSeconds = e.timeoutSeconds,
        postWaitSeconds = e.postWaitSeconds,
        gapSeconds = e.gapSeconds,
        options = e.options.mapKeys { it.key.key },
        captionOverrides = e.captionOverrides.mapKeys { it.key.key },
        ignoreMediaRules = e.ignoreMediaRules,
        ignoreMemory = e.ignoreMemory,
        alwaysAsk = e.alwaysAsk,
        keepOpen = e.keepOpen,
    )

    fun toEntity(m: PostJobModel) = PostJobEntity(
        media = m.media.map { PostMediaEntity(it.uri, it.name, it.isVideo) },
        caption = m.caption,
        hashtags = m.hashtags,
        platforms = m.platforms.mapNotNull(::platformOf),
        live = m.live,
        timeoutSeconds = m.timeoutSeconds,
        postWaitSeconds = m.postWaitSeconds,
        gapSeconds = m.gapSeconds,
        options = m.options.mapNotNull { (k, v) -> platformOf(k)?.let { it to v } }.toMap(),
        captionOverrides = m.captionOverrides.mapNotNull { (k, v) -> platformOf(k)?.let { it to v } }.toMap(),
        ignoreMediaRules = m.ignoreMediaRules,
        ignoreMemory = m.ignoreMemory,
        alwaysAsk = m.alwaysAsk,
        keepOpen = m.keepOpen,
    )

    private fun platformOf(key: String) = PlatformId.entries.firstOrNull { it.key == key }
}
