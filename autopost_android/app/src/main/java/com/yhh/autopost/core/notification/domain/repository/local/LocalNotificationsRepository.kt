package com.yhh.autopost.core.notification.domain.repository.local

import android.app.Notification
import android.content.Intent
import com.yhh.autopost.core.notification.domain.entity.NotificationChannelEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPayloadEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPermissionStatusEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationTapEventEntity
import kotlinx.coroutines.flow.SharedFlow

/** Same contract as hamropoints' `LocalNotificationsRepository`. */
interface LocalNotificationsRepository {
    val isInitialized: Boolean
    val onTap: SharedFlow<NotificationTapEventEntity>

    /** Creates the default channels plus [channels]. Safe to call more than once. */
    fun initialize(channels: List<NotificationChannelEntity> = emptyList())

    fun show(payload: NotificationPayloadEntity)

    /** The built notification, for a foreground service's `startForeground`. */
    fun build(payload: NotificationPayloadEntity): Notification

    fun cancel(id: Int)
    fun cancelAll()

    fun permissionStatus(): NotificationPermissionStatusEntity

    /**
     * Called with the Intent that opened the app or a button's broadcast.
     * Emits an [onTap] event if it came from one of our notifications.
     */
    fun handleIntent(intent: Intent?)
}
