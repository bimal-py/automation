package com.yhh.autopost.core.notification.data.repository.local

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yhh.autopost.core.notification.domain.repository.local.LocalNotificationsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Receives taps on notification buttons and forwards them to `onTap`. */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: LocalNotificationsRepository

    override fun onReceive(context: Context, intent: Intent) {
        repository.handleIntent(intent)
    }
}
