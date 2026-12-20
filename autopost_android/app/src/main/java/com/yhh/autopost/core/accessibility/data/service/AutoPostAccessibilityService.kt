package com.yhh.autopost.core.accessibility.data.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.yhh.autopost.core.accessibility.data.driver.ProgressOverlay
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Android starts this service when you switch on "AutoPost poster" in
 * Settings > Accessibility. While it runs, it can read other apps' screens and
 * tap / type in them. It does nothing by itself: the posting run calls
 * [driver] when it needs to act.
 */
@AndroidEntryPoint
class AutoPostAccessibilityService : AccessibilityService() {

    @Inject lateinit var bridge: AccessibilityBridge

    val driver: UiDriver by lazy { UiDriver(this) }
    val overlay: ProgressOverlay by lazy { ProgressOverlay(this) }

    /** When the screen last changed; used to wait until an app is idle. */
    @Volatile var lastEventAt: Long = SystemClock.uptimeMillis()
        private set

    /** Class of the last full screen shown, e.g. "com.instagram....ReelShareActivity". */
    @Volatile var lastScreenClass: String = ""
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        bridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        lastEventAt = SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val cls = event.className?.toString().orEmpty()
            // Popups report "android.widget.FrameLayout"; keep the real screen name.
            if (cls.isNotBlank() && !cls.startsWith("android.widget.") && !cls.startsWith("android.view.")) {
                lastScreenClass = cls
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        overlay.hide()
        bridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        overlay.hide()
        bridge.detach(this)
        super.onDestroy()
    }
}
