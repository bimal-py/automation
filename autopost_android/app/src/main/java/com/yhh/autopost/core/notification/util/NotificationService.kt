package com.yhh.autopost.core.notification.util

import android.app.Notification
import android.content.Intent
import com.yhh.autopost.core.notification.domain.entity.NotificationChannelEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPayloadEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPermissionStatusEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationTapEventEntity
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one entry point for notifications, like hamropoints'
 * `NotificationService.instance`. It only delegates to
 * [LocalNotificationsRepository]; Hilt makes it a singleton.
 *
 * Usage: inject it, then `notificationService.show(payload)`.
 */
@Singleton
class NotificationService @Inject constructor(
    private val repository: LocalNotificationsRepository,
) {
    val isInitialized: Boolean get() = repository.isInitialized
    val onTap: SharedFlow<NotificationTapEventEntity> get() = repository.onTap

    fun initialize(additionalChannels: List<NotificationChannelEntity> = emptyList()) =
        repository.initialize(additionalChannels)

    fun show(payload: NotificationPayloadEntity) = repository.show(payload)

    fun build(payload: NotificationPayloadEntity): Notification = repository.build(payload)

    fun cancel(id: Int) = repository.cancel(id)

    fun cancelAll() = repository.cancelAll()

    fun permissionStatus(): NotificationPermissionStatusEntity = repository.permissionStatus()

    /** Pass the Intent that opened the activity (onCreate / onNewIntent). */
    fun handleIntent(intent: Intent?) = repository.handleIntent(intent)
}
