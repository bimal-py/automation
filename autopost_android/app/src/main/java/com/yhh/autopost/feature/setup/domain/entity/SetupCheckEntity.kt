package com.yhh.autopost.feature.setup.domain.entity

/** One line of the setup checklist (the Mac tool's `doctor` command). */
data class SetupCheckEntity(
    val id: SetupCheckId,
    val title: String,
    val ok: Boolean,
    val detail: String,
    /** Posting cannot start until this is ok. */
    val required: Boolean,
)

enum class SetupCheckId {
    ACCESSIBILITY,
    BACKGROUND,
    NOTIFICATIONS,
    BATTERY,
    VIDEOS,
    APP_TIKTOK,
    APP_INSTAGRAM,
    APP_FACEBOOK,
    APP_YOUTUBE,
    APP_PINTEREST,
    APP_LINKEDIN,
    APP_REDDIT,
}
