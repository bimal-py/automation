package com.yhh.autopost.feature.post.domain.entity

/**
 * Remembered between app starts. Live/dry run is not: every start is a dry
 * run until you switch it, so nothing is posted by accident.
 */
data class PostSettingsEntity(
    val platforms: Set<PlatformId> = PlatformId.entries.toSet(),
    /** Per app: option id → value ("on", "off", or a choice). Missing = leave the app's default. */
    val options: Map<PlatformId, Map<String, String>> = emptyMap(),
)
