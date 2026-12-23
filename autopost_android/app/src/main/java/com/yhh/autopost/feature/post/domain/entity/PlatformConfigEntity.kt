package com.yhh.autopost.feature.post.domain.entity

/**
 * What the screens need to know from platforms.json: each app and the
 * settings it offers in its "Customize" popup, plus which file was loaded.
 */
data class PlatformConfigEntity(
    val platforms: List<PlatformInfoEntity> = emptyList(),
    /** Where the file came from. */
    val source: ConfigSource = ConfigSource.BUILT_IN,
    /** Path of the editable copy on the phone (it may not exist yet). */
    val editablePath: String = "",
    /** Set when the editable copy could not be read; the built-in file is used instead. */
    val error: String? = null,
) {
    fun platform(id: PlatformId): PlatformInfoEntity? = platforms.firstOrNull { it.id == id }
}

enum class ConfigSource { BUILT_IN, EDITED_COPY }

data class PlatformInfoEntity(
    val id: PlatformId,
    val options: List<PlatformOptionEntity>,
    /** What this app takes in one post (photos, videos, how many). */
    val media: MediaRulesEntity = MediaRulesEntity(),
)

/**
 * What one app accepts in a single post, from platforms.json "media".
 * E.g. Instagram: up to 20 photos and videos mixed (a carousel);
 * TikTok: several photos (photo mode) or one video, not both.
 */
data class MediaRulesEntity(
    val photos: Boolean = true,
    val videos: Boolean = true,
    /** Photos and videos together in one post. */
    val mixed: Boolean = false,
    /** Most items in one post. */
    val maxItems: Int = 1,
    /** Most videos in one post. */
    val maxVideos: Int = 1,
) {
    /** Why this app can't take [photos] photos and [videos] videos, or null if it can. */
    fun problem(photos: Int, videos: Int): String? = when {
        photos + videos == 0 -> null
        photos > 0 && !this.photos -> "takes no photos"
        videos > 0 && !this.videos -> "takes no videos"
        photos > 0 && videos > 0 && !mixed -> "can't mix photos and videos"
        videos > maxVideos -> if (maxVideos == 1) "takes one video at a time" else "takes at most $maxVideos videos"
        photos + videos > maxItems -> "takes at most $maxItems items"
        else -> null
    }
}

data class PlatformOptionEntity(
    val id: String,
    val label: String,
    val description: String,
    val type: OptionType,
    /** For [OptionType.CHOICE]. */
    val choices: List<OptionChoiceEntity> = emptyList(),
) {
    /** "on" → "On", "only_me" → "Only you". */
    fun valueLabel(value: String): String = when (type) {
        OptionType.SWITCH -> if (value == ON) "On" else "Off"
        OptionType.CHOICE -> choices.firstOrNull { it.value == value }?.label ?: value
        OptionType.TEXT -> value
    }

    companion object {
        const val ON = "on"
        const val OFF = "off"
    }
}

/** TEXT: typed by you in Customize (e.g. a Pinterest board name); used by the run itself, not tapped. */
enum class OptionType { SWITCH, CHOICE, TEXT }

data class OptionChoiceEntity(val value: String, val label: String)
