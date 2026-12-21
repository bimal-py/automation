package com.yhh.autopost.feature.media.domain.entity

/**
 * One photo or video as the social apps will receive it: the phone's own file
 * when it can be posted as it is, else a converted copy in Movies/AutoPost
 * (videos) or Pictures/AutoPost (photos).
 */
data class PreparedMediaEntity(
    /** content://media/... — shared to the apps with read permission. */
    val uri: String,
    /** Exact type, e.g. "video/mp4" or "image/jpeg". Instagram ignores wildcard types like "video". */
    val mime: String,
    val displayName: String,
    val sizeBytes: Long,
    /** True if it had to be converted (video: HDR / 10-bit / 4K / not H.264; photo: HEIC → JPEG). */
    val converted: Boolean,
    /** True if the same file was already saved by an earlier run. */
    val reused: Boolean,
    /** Short description of the source, e.g. "3840x2160 hevc HDR" or "photo 4032x3024". */
    val sourceInfo: String,
    /** True if this is the phone's own file (picked from AutoPost's grid): nothing was copied. */
    val original: Boolean = false,
) {
    val isVideo: Boolean get() = mime.startsWith("video/")
}

/** One progress update while preparing. */
data class MediaProgressEntity(val message: String, val fraction: Float? = null)
