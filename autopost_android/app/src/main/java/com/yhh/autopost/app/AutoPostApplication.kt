package com.yhh.autopost.app

import android.app.Application
import com.yhh.autopost.core.notification.util.NotificationService
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Like hamropoints' main(): set up DI (Hilt, = get_it + injectable) and the
 * NotificationService before any screen opens.
 */
@HiltAndroidApp
class AutoPostApplication : Application() {
    @Inject lateinit var notificationService: NotificationService

    override fun onCreate() {
        super.onCreate()
        notificationService.initialize()
    }
}
