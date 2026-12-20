package com.yhh.autopost.feature.post.data.model

import kotlinx.serialization.Serializable

/** The JSON form of a job, passed to the foreground service inside its Intent. */
@Serializable
data class PostJobModel(
    val videoUri: String,
    val caption: String,
    val hashtags: List<String>,
    val platforms: List<String>,
    val live: Boolean,
    val timeoutSeconds: Int,
    val postWaitSeconds: Int,
    val gapSeconds: Int,
)
