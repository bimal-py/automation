package com.yhh.autopost.core.accessibility.data.driver

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * The full-screen loader shown on top of TikTok / Instagram / Facebook while
 * AutoPost works, styled like Digital Patro's `showPopupLoading`: a light dim,
 * and a grey card with the ink-drop loader, what is happening, and a Stop button.
 *
 * An accessibility service may draw this window (TYPE_ACCESSIBILITY_OVERLAY)
 * without the "draw over other apps" permission. It covers the whole screen and
 * swallows the user's taps, so nobody can disturb a run. AutoPost's own work is
 * not blocked:
 *  - taps on buttons (ACTION_CLICK), typing and Back / Home go straight to the
 *    app, not through the screen;
 *  - the rare coordinate tap calls [setPassThrough] around itself;
 *  - screenshots call [setHiddenForCapture].
 *
 * While AutoPost itself is in front (preparing the video) the window lets taps
 * through and shows nothing: the in-app loader is already on screen.
 *
 * Safety: if nobody calls [show] for [WATCHDOG_MS] the window removes itself,
 * so a stuck run can never lock the phone.
 */
class ProgressOverlay(
    private val service: AccessibilityService,
    /** False once Android has switched the service off: its window pass is gone then. */
    private val isConnected: () -> Boolean,
    private val isOwnAppInFront: () -> Boolean,
) {
    private val main = Handler(Looper.getMainLooper())

    /**
     * Asked for when needed, not kept from the start: the service's WindowManager
     * carries the pass (token) that lets it draw over other apps.
     */
    private val windowManager: WindowManager get() = service.getSystemService(WindowManager::class.java)

    private var root: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var content: View? = null
    private var titleView: TextView? = null
    private var detailView: TextView? = null
    private var progressView: ProgressBar? = null
    private var stopView: TextView? = null
    private var hintView: TextView? = null
    private var cardView: View? = null
    private var optionsView: LinearLayout? = null
    private var marksView: FrameLayout? = null

    /**
     * The answer the person tapped in the loader ([ask]): the option's index,
     * or null while nothing is tapped. Read by the run from its own thread.
     */
    @Volatile
    var answer: Int? = null
        private set

    private var onStop: (() -> Unit)? = null
    private var stopArmed = false
    private var stopping = false
    private var hiddenForCapture = false
    private var passThrough = false
    private var ownAppInFront = false

    private val watchdog = Runnable { removeWindow() }
    private val disarmStop = Runnable {
        stopArmed = false
        renderStop()
    }

    /**
     * Shows or updates the loader. [progress] 0..1 adds a thin bar; [onStop]
     * adds the Stop button (tap twice, so a stray tap can't end a run).
     */
    fun show(title: String, detail: String? = null, progress: Float? = null, onStop: (() -> Unit)? = null) = main.post {
        if (root == null && !create()) return@post
        this.onStop = onStop
        titleView?.text = title
        detailView?.text = detail.orEmpty()
        detailView?.visibility = if (detail.isNullOrBlank()) View.GONE else View.VISIBLE
        progressView?.apply {
            visibility = if (progress == null) View.GONE else View.VISIBLE
            if (progress != null) setProgress((progress.coerceIn(0f, 1f) * 1000).toInt())
        }
        renderStop()
        main.removeCallbacks(watchdog)
        main.postDelayed(watchdog, WATCHDOG_MS)
    }

    fun hide() = main.post { removeWindow() }

    /** A box drawn around a button on the app, with an optional number ("1") in its corner. */
    data class Mark(val bounds: Rect, val number: String? = null)

    /**
     * A question in the loader: one button per option (the answer lands in
     * [answer]), and boxes around [marks] (screen pixels) so the person sees
     * which buttons on the app AutoPost means. [hint]: the small line at the bottom.
     */
    fun ask(options: List<String>, marks: List<Mark> = emptyList(), hint: String = "Answer here, or tap Stop") = main.post {
        answer = null
        val box = optionsView ?: return@post
        box.removeAllViews()
        options.forEachIndexed { i, text ->
            box.addView(
                optionButton(text, primary = i == 0).apply { setOnClickListener { answer = i } },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(8) },
            )
        }
        box.visibility = View.VISIBLE
        hintView?.text = hint
        placeMarks(marks)
    }

    /** Back to the plain loader. */
    fun clearAsk() = main.post {
        answer = null
        optionsView?.apply {
            removeAllViews()
            visibility = View.GONE
        }
        hintView?.text = HINT
        placeMarks(emptyList())
    }

    private fun optionButton(text: String, primary: Boolean) = TextView(service).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        gravity = Gravity.CENTER
        minHeight = dp(40)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(16), dp(6), dp(16), dp(6))
        setTextColor(if (primary) Color.WHITE else INK)
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(if (primary) INK else Color.TRANSPARENT)
            setStroke(dp(1), INK)
        }
        isClickable = true
    }

    /** Boxes (and numbers) around the app's buttons, and the card moved out of their way. */
    private fun placeMarks(marks: List<Mark>) {
        val layer = marksView ?: return
        val card = cardView ?: return
        layer.removeAllViews()
        val shown = marks.filterNot { it.bounds.isEmpty }
        if (shown.isEmpty()) {
            card.layoutParams = (card.layoutParams as FrameLayout.LayoutParams).apply {
                gravity = Gravity.CENTER
                topMargin = 0
                bottomMargin = 0
            }
            return
        }
        val pad = dp(5)
        shown.forEach { mark ->
            val b = mark.bounds
            layer.addView(
                View(service).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat()
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(3), HIGHLIGHT)
                    }
                },
                FrameLayout.LayoutParams(b.width() + pad * 2, b.height() + pad * 2).apply {
                    gravity = Gravity.TOP or Gravity.START
                    leftMargin = b.left - pad
                    topMargin = b.top - pad
                },
            )
            mark.number?.let { number ->
                val size = dp(24)
                layer.addView(
                    TextView(service).apply {
                        text = number
                        setTextColor(INK)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        typeface = Typeface.create(Typeface.DEFAULT, 700, false)
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(HIGHLIGHT)
                        }
                    },
                    FrameLayout.LayoutParams(size, size).apply {
                        gravity = Gravity.TOP or Gravity.START
                        leftMargin = (b.left - pad - size / 3).coerceAtLeast(0)
                        topMargin = (b.top - pad - size / 3).coerceAtLeast(0)
                    },
                )
            }
        }
        // The card goes to the half of the screen with fewer marked buttons.
        val screenHeight = service.resources.displayMetrics.heightPixels
        val low = shown.count { it.bounds.centerY() > screenHeight / 2 }
        val cardUp = low * 2 >= shown.size
        card.layoutParams = (card.layoutParams as FrameLayout.LayoutParams).apply {
            gravity = Gravity.CENTER_HORIZONTAL or (if (cardUp) Gravity.TOP else Gravity.BOTTOM)
            topMargin = if (cardUp) dp(72) else 0
            bottomMargin = if (cardUp) 0 else dp(72)
        }
    }

    /** Hide / show again around a screenshot so the loader is not in the picture. */
    fun setHiddenForCapture(hidden: Boolean) = main.post {
        hiddenForCapture = hidden
        applyState()
    }

    /**
     * Lets touches through while AutoPost does a finger-like tap by
     * coordinates; otherwise our own window would catch that tap.
     */
    fun setPassThrough(on: Boolean) = main.post {
        passThrough = on
        applyState()
    }

    /** Called on window changes: is AutoPost itself in front now? */
    fun refresh() = main.post {
        if (root == null) return@post
        val own = runCatching(isOwnAppInFront).getOrDefault(false)
        if (own != ownAppInFront) {
            ownAppInFront = own
            applyState()
        }
    }

    private fun removeWindow() {
        main.removeCallbacks(watchdog)
        main.removeCallbacks(disarmStop)
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        params = null
        content = null
        titleView = null
        detailView = null
        progressView = null
        stopView = null
        hintView = null
        cardView = null
        optionsView = null
        marksView = null
        answer = null
        onStop = null
        stopArmed = false
        stopping = false
        hiddenForCapture = false
        passThrough = false
    }

    /** Touch blocking and visibility follow the current situation. */
    private fun applyState() {
        val view = root ?: return
        val p = params ?: return
        content?.visibility = if (hiddenForCapture || ownAppInFront) View.INVISIBLE else View.VISIBLE
        val flags = if (passThrough || ownAppInFront) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        if (p.flags != flags) {
            p.flags = flags
            runCatching { windowManager.updateViewLayout(view, p) }
        }
    }

    private fun onStopTapped() {
        if (stopping || onStop == null) return
        if (!stopArmed) {
            stopArmed = true
            renderStop()
            main.postDelayed(disarmStop, STOP_CONFIRM_MS)
            return
        }
        main.removeCallbacks(disarmStop)
        stopArmed = false
        stopping = true
        renderStop()
        onStop?.invoke()
    }

    private fun renderStop() {
        val button = stopView ?: return
        button.visibility = if (onStop == null) View.GONE else View.VISIBLE
        button.text = when {
            stopping -> "Stopping…"
            stopArmed -> "Tap again to stop"
            else -> "Stop"
        }
        val danger = stopArmed || stopping
        button.setTextColor(if (danger) Color.WHITE else INK)
        (button.background as? GradientDrawable)?.apply {
            setColor(if (danger) DANGER else Color.TRANSPARENT)
            setStroke(dp(1), if (danger) DANGER else INK)
        }
        button.isEnabled = !stopping
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics).toInt()

    /** Adds the window; false if Android refused (e.g. accessibility was just switched off). */
    private fun create(): Boolean {
        // Without a live connection Android throws BadTokenException, which would
        // crash the app, and a crash makes Android switch the service off.
        if (!isConnected()) return false
        val ctx: Context = service
        val semiBold = Typeface.create(Typeface.DEFAULT, 600, false)

        val drop = InkDropView(ctx, dp(30).toFloat(), INK)
        val title = TextView(ctx).apply {
            setTextColor(INK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = semiBold
            gravity = Gravity.CENTER
            maxWidth = dp(240)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val detail = TextView(ctx).apply {
            setTextColor(0xFF4A4A4A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            maxWidth = dp(240)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        val progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            isIndeterminate = false
            progressTintList = ColorStateList.valueOf(INK)
            progressBackgroundTintList = ColorStateList.valueOf(0x33000000)
            visibility = View.GONE
        }
        val stop = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = semiBold
            gravity = Gravity.CENTER
            minHeight = dp(40)
            minWidth = dp(120)
            setPadding(dp(20), dp(8), dp(20), dp(8))
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat() }
            isClickable = true
            setOnClickListener { onStopTapped() }
        }
        val options = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val hint = TextView(ctx).apply {
            text = HINT
            setTextColor(0xFF6B6B6B.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
        }

        fun gap(v: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(v) }

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumWidth = dp(150)
            minimumHeight = dp(150)
            setPadding(dp(24), dp(24), dp(24), dp(20))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(CARD)
            }
            elevation = dp(6).toFloat()
            addView(drop)
            addView(title, gap(24))
            addView(detail, gap(6))
            addView(progress, LinearLayout.LayoutParams(dp(200), dp(4)).apply { topMargin = dp(12) })
            addView(options, LinearLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(stop, gap(20))
            addView(hint, gap(10))
        }

        val marks = FrameLayout(ctx)
        val dim = FrameLayout(ctx).apply {
            setBackgroundColor(SCRIM)
            addView(marks, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(
                card,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
            )
        }
        // The outer frame stays visible (and keeps the screen on) even while
        // the dim + card are hidden for a screenshot or while AutoPost is in front.
        val frame = FrameLayout(ctx).apply {
            addView(dim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            BASE_FLAGS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Cover the status and navigation bars too, so nothing below can be tapped.
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        ownAppInFront = runCatching(isOwnAppInFront).getOrDefault(false)
        try {
            windowManager.addView(frame, p)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "overlay not shown: the accessibility service is not connected", e)
            return false
        }
        root = frame
        params = p
        content = dim
        titleView = title
        detailView = detail
        progressView = progress
        stopView = stop
        hintView = hint
        cardView = card
        optionsView = options
        marksView = marks
        applyState()
        return true
    }

    private companion object {
        const val TAG = "ProgressOverlay"
        const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            // The screen must not time out mid-run: a locked phone cannot be tapped.
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

        /** Runs report at least every few seconds; a minute of silence means something broke. */
        const val WATCHDOG_MS = 60_000L
        const val STOP_CONFIRM_MS = 3_000L

        // Digital Patro's loader colours.
        const val CARD = 0xFFD6D4D4.toInt()
        const val INK = 0xFF1F1F1F.toInt()
        const val SCRIM = 0x33000000
        const val DANGER = 0xFFB3261E.toInt()
        const val HIGHLIGHT = 0xFFFFC107.toInt()
        const val HINT = "Touch is paused until AutoPost finishes"
    }
}
