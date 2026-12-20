package com.yhh.autopost.core.util

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Phone state that decides whether a run can work at all. */
@Singleton
class DeviceHelper @Inject constructor(@ApplicationContext private val context: Context) {

    /** Android won't pause or kill AutoPost to save battery. */
    fun ignoresBatteryOptimizations(): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /**
     * Settings > Apps > AutoPost > Battery > "Restricted". In this mode Android
     * may refuse to keep the posting service running.
     */
    fun isBackgroundRestricted(): Boolean =
        context.getSystemService(ActivityManager::class.java).isBackgroundRestricted

    /** Screen on and not on the lock screen: accessibility can't act on a locked phone. */
    fun isScreenOnAndUnlocked(): Boolean {
        val screenOn = context.getSystemService(PowerManager::class.java).isInteractive
        val locked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        return screenOn && !locked
    }
}
