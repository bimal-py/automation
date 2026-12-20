package com.yhh.autopost.feature.video.domain.entity

/** The video as the social apps will receive it: a MediaStore item in Movies/AutoPost. */
data class PreparedVideoEntity(
    /** content://media/... — shared to the apps with read permission. */
    val uri: String,
    /** Exact type, e.g. "video/mp4". Instagram ignores the "video" wildcard type. */
    val mime: String,
    val displayName: String,
    val sizeBytes: Long,
    /** True if it had to be converted (HDR / 10-bit / 4K / not H.264). */
    val converted: Boolean,
    /** True if the same file was already in Movies/AutoPost from an earlier run. */
    val reused: Boolean,
    /** Short description of the source, e.g. "3840x2160 hevc HDR". */
    val sourceInfo: String,
)

/** One progress update while preparing. */
data class VideoProgressEntity(val message: String, val fraction: Float? = null)
