package com.yhh.autopost.core.notification.domain.entity

/** One notification to show. Same idea as hamropoints' `NotificationPayloadEntity`. */
data class NotificationPayloadEntity(
    val id: Int,
    val title: String,
    val body: String,
    val channel: String = NotificationChannelsEntity.DEFAULT_ID,
    val priority: NotificationPriority = NotificationPriority.NORMAL,
    val sound: Boolean = true,
    val data: Map<String, String> = emptyMap(),
    val actions: List<NotificationActionEntity> = emptyList(),
    /** Can't be swiped away (used by the "posting..." notification). */
    val ongoing: Boolean = false,
    /** Update quietly: no sound / vibration when the same id is shown again. */
    val onlyAlertOnce: Boolean = false,
    val progress: NotificationProgressEntity? = null,
)

enum class NotificationPriority { MIN, LOW, NORMAL, HIGH, MAX }

/** A button under the notification. Taps arrive in `NotificationService.onTap` with [id]. */
data class NotificationActionEntity(val id: String, val label: String)

/** A progress bar inside the notification. */
data class NotificationProgressEntity(val max: Int, val current: Int, val indeterminate: Boolean = false)
