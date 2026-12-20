package com.yhh.autopost.core.notification.data.repository.local

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yhh.autopost.core.notification.data.mapper.NotificationPayloadMapper
import com.yhh.autopost.core.notification.data.model.NotificationPayloadModel
import com.yhh.autopost.core.notification.domain.entity.NotificationChannelEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationChannelsEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPayloadEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPermissionStatusEntity
import com.yhh.autopost.core.notification.domain.entity.NotificationPriority
import com.yhh.autopost.core.notification.domain.entity.NotificationTapEventEntity
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
import com.yhh.autopost.core.notification.util.NotificationConstants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * hamropoints' `LocalNotificationsRepositoryImpl`, written against Android's
 * own NotificationManager instead of the flutter_local_notifications plugin.
 */
@Singleton
class LocalNotificationsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mapper: NotificationPayloadMapper,
    private val json: Json,
) : LocalNotificationsRepository {

    private val manager = NotificationManagerCompat.from(context)
    private val _onTap = MutableSharedFlow<NotificationTapEventEntity>(extraBufferCapacity = 8)

    override var isInitialized: Boolean = false
        private set

    override val onTap: SharedFlow<NotificationTapEventEntity> = _onTap.asSharedFlow()

    override fun initialize(channels: List<NotificationChannelEntity>) {
        if (isInitialized) return
        (NotificationChannelsEntity.defaults + channels).forEach { ch ->
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(ch.id, ch.importance.toImportance())
                    .setName(ch.name)
                    .setDescription(ch.description)
                    .setShowBadge(ch.showBadge)
                    .apply { if (!ch.sound) setSound(null, null) }
                    .build(),
            )
        }
        isInitialized = true
    }

    @SuppressLint("MissingPermission") // checked by areNotificationsEnabled()
    override fun show(payload: NotificationPayloadEntity) {
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(payload.id, build(payload))
        } catch (_: SecurityException) {
            // Permission was taken away between the check and the call.
        }
    }

    override fun build(payload: NotificationPayloadEntity): Notification {
        val encoded = json.encodeToString(NotificationPayloadModel.serializer(), mapper.toModel(payload))
        val builder = NotificationCompat.Builder(context, payload.channel)
            .setSmallIcon(NotificationConstants.androidIcon)
            .setColor(NotificationConstants.androidColor)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(payload.priority.toCompatPriority())
            .setOngoing(payload.ongoing)
            .setOnlyAlertOnce(payload.onlyAlertOnce)
            .setSilent(!payload.sound)
            .setAutoCancel(!payload.ongoing)
            .setContentIntent(openAppIntent(payload.id, encoded))

        payload.progress?.let { builder.setProgress(it.max, it.current, it.indeterminate) }
        payload.actions.forEachIndexed { index, action ->
            builder.addAction(0, action.label, buttonIntent(payload.id * 31 + index + 1, encoded, action.id))
        }
        return builder.build()
    }

    override fun cancel(id: Int) = manager.cancel(id)

    override fun cancelAll() = manager.cancelAll()

    override fun permissionStatus(): NotificationPermissionStatusEntity {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return if (granted && manager.areNotificationsEnabled()) {
            NotificationPermissionStatusEntity.GRANTED
        } else {
            NotificationPermissionStatusEntity.DENIED
        }
    }

    override fun handleIntent(intent: Intent?) {
        val raw = intent?.getStringExtra(NotificationConstants.EXTRA_PAYLOAD) ?: return
        val model = runCatching { json.decodeFromString(NotificationPayloadModel.serializer(), raw) }
            .getOrNull() ?: return
        _onTap.tryEmit(
            NotificationTapEventEntity(
                payload = mapper.toEntity(model),
                actionId = intent.getStringExtra(NotificationConstants.EXTRA_ACTION_ID),
            ),
        )
        // Handled: don't fire again when the activity is recreated.
        intent.removeExtra(NotificationConstants.EXTRA_PAYLOAD)
    }

    /** Tapping the notification opens AutoPost (its launcher screen). */
    private fun openAppIntent(requestCode: Int, encoded: String): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        launch.putExtra(NotificationConstants.EXTRA_PAYLOAD, encoded)
        return PendingIntent.getActivity(
            context,
            requestCode,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** A button ("Stop") goes to [NotificationActionReceiver] without opening the app. */
    private fun buttonIntent(requestCode: Int, encoded: String, actionId: String): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(NotificationConstants.ACTION_BUTTON)
            .putExtra(NotificationConstants.EXTRA_PAYLOAD, encoded)
            .putExtra(NotificationConstants.EXTRA_ACTION_ID, actionId)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun NotificationPriority.toImportance(): Int = when (this) {
        NotificationPriority.MIN -> NotificationManagerCompat.IMPORTANCE_MIN
        NotificationPriority.LOW -> NotificationManagerCompat.IMPORTANCE_LOW
        NotificationPriority.NORMAL -> NotificationManagerCompat.IMPORTANCE_DEFAULT
        NotificationPriority.HIGH -> NotificationManagerCompat.IMPORTANCE_HIGH
        NotificationPriority.MAX -> NotificationManagerCompat.IMPORTANCE_MAX
    }

    private fun NotificationPriority.toCompatPriority(): Int = when (this) {
        NotificationPriority.MIN -> NotificationCompat.PRIORITY_MIN
        NotificationPriority.LOW -> NotificationCompat.PRIORITY_LOW
        NotificationPriority.NORMAL -> NotificationCompat.PRIORITY_DEFAULT
        NotificationPriority.HIGH -> NotificationCompat.PRIORITY_HIGH
        NotificationPriority.MAX -> NotificationCompat.PRIORITY_MAX
    }
}
