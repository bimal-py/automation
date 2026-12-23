package com.yhh.autopost.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yhh.autopost.core.accessibility.data.service.AccessibilityBridge
import com.yhh.autopost.core.vision.ScreenTextReader
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * DEBUG BUILDS ONLY. The remote control without opening a screen:
 * adb shell am broadcast -n com.yhh.autopost/.debug.RemoteReceiver --es remote list
 */
@AndroidEntryPoint
class RemoteReceiver : BroadcastReceiver() {
    @Inject lateinit var bridge: AccessibilityBridge
    @Inject lateinit var reader: ScreenTextReader

    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.getStringExtra("remote") ?: return
        DebugRemote(bridge, reader).run(command, startDelayMs = 0)
    }
}
