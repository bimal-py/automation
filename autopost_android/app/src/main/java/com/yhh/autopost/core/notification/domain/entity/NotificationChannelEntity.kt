package com.yhh.autopost.core.notification.domain.entity

data class NotificationChannelEntity(
    val id: String,
    val name: String,
    val description: String = "",
    val importance: NotificationPriority = NotificationPriority.NORMAL,
    val sound: Boolean = true,
    val showBadge: Boolean = true,
)

/** The channels every install gets (hamropoints' `NotificationChannelsEntity.defaults`). */
object NotificationChannelsEntity {
    const val DEFAULT_ID = "default"
    const val HIGH_PRIORITY_ID = "high_priority"
    const val POST_PROGRESS_ID = "post_progress"

    val default = NotificationChannelEntity(DEFAULT_ID, "General")
    val highPriority = NotificationChannelEntity(
        HIGH_PRIORITY_ID,
        "High priority",
        description = "Posting finished or failed",
        importance = NotificationPriority.MAX,
    )

    /** Quiet, always-there notification while a posting run is going on. */
    val postProgress = NotificationChannelEntity(
        POST_PROGRESS_ID,
        "Posting progress",
        description = "Shows what AutoPost is doing right now",
        importance = NotificationPriority.LOW,
        sound = false,
        showBadge = false,
    )

    val defaults = listOf(default, highPriority, postProgress)
}
