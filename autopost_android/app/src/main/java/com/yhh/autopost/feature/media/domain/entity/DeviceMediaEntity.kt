package com.yhh.autopost.feature.media.domain.entity

/** A photo or video that is already on the phone (from Android's media library or picker). */
data class DeviceMediaEntity(
    /** content://media/external/{images|video}/media/<id>: also what the social apps receive. */
    val uri: String,
    val name: String,
    /** True for a video, false for a photo. */
    val isVideo: Boolean = true,
    /** e.g. "video/mp4", "image/jpeg" ("" when unknown). */
    val mime: String = "",
    /** 0 when unknown, and always 0 for a photo. */
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    /** e.g. "DCIM/Camera/" ("" when unknown). */
    val folder: String = "",
) {
    /**
     * Picked with Android's own picker ("Files"). Access to such a file ends
     * when AutoPost closes, so it is copied once before posting and can't be
     * reused from History later.
     */
    val fromPicker: Boolean get() = "/picker" in uri
}

/** How much of the phone's photos and videos AutoPost may see. */
enum class MediaAccess {
    /** Not allowed yet: only Android's picker works. */
    NONE,

    /** Android 14+: only the items you selected ("Allow limited access"). */
    PARTIAL,
    FULL,
}
