package com.yhh.autopost.feature.post.data.model

import kotlinx.serialization.Serializable

/** The JSON form of a job, passed to the foreground service inside its Intent. */
@Serializable
data class PostJobModel(
    val media: List<PostMediaModel>,
    val caption: String,
    val hashtags: List<String>,
    val platforms: List<String>,
    val live: Boolean,
    val timeoutSeconds: Int,
    val postWaitSeconds: Int,
    val gapSeconds: Int,
    /** app key → (option id → value). */
    val options: Map<String, Map<String, String>> = emptyMap(),
    /** app key → caption. */
    val captionOverrides: Map<String, String> = emptyMap(),
    val ignoreMediaRules: Boolean = false,
    val ignoreMemory: Boolean = false,
    val alwaysAsk: Boolean = false,
    val keepOpen: Boolean = false,
)

@Serializable
data class PostMediaModel(val uri: String, val name: String = "", val isVideo: Boolean = true)
