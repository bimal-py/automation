package com.yhh.autopost.core.accessibility.data.driver

import android.accessibilityservice.AccessibilityService
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * The small dark "pill" shown on top of TikTok / Instagram / Facebook while
 * AutoPost works: a spinner + "TikTok · typing caption".
 *
 * An accessibility service may draw such a window (TYPE_ACCESSIBILITY_OVERLAY)
 * without the "draw over other apps" permission. It ignores touches, so it
 * never blocks the app below. It hides itself while a screenshot is taken.
 */
class ProgressOverlay(private val service: AccessibilityService) {

    private val main = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private var titleView: TextView? = null
    private var detailView: TextView? = null

    fun show(title: String, detail: String? = null) = main.post {
        val view = root ?: create()
        titleView?.text = title
        detailView?.text = detail.orEmpty()
        detailView?.visibility = if (detail.isNullOrBlank()) View.GONE else View.VISIBLE
        view.visibility = View.VISIBLE
    }

    fun hide() = main.post {
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        titleView = null
        detailView = null
    }

    /** Hide / show again around a screenshot so the pill is not in the picture. */
    fun setHiddenForCapture(hidden: Boolean) = main.post {
        root?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    private fun create(): LinearLayout {
        val ctx = service
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

        val spinner = ProgressBar(ctx, null, android.R.attr.progressBarStyleSmall).apply {
            indeterminateTintList = ColorStateList.valueOf(Color.WHITE)
        }
        val title = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
        }
        val detail = TextView(ctx).apply {
            setTextColor(0xCCFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 2
        }
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
            addView(title)
            addView(detail)
        }
        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(0xE6202020.toInt())
            }
            addView(spinner, LinearLayout.LayoutParams(dp(18), dp(18)))
            addView(texts)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // The screen must not time out mid-run: a locked phone cannot be tapped.
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(56)
        }
        windowManager.addView(pill, params)
        root = pill
        titleView = title
        detailView = detail
        return pill
    }
}
