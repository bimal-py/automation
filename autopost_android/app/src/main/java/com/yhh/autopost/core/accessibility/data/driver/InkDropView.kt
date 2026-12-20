package com.yhh.autopost.core.accessibility.data.driver

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.PI
import kotlin.math.ceil

/**
 * Digital Patro's `InkDrop` loader (calendar/lib/common/widgets/loading/ink_drop.dart)
 * as a plain Android View, because the overlay window lives in the accessibility
 * service and has no Compose host.
 *
 * One 1.4 s loop on a faint ring:
 *   0.05–0.40  a drop falls from the top to the bottom of the ring
 *   0.38–0.90  it spreads both ways around the ring
 *   0.90–1.00  it splashes into four short arcs that shrink away
 */
class InkDropView(
    context: Context,
    private val sizePx: Float,
    private val color: Int,
    private val ringColor: Int = 0x1A000000,
) : View(context) {

    private val stroke = sizePx / 5f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = stroke
    }
    private val oval = RectF()

    /** Flutter's Curves.easeInCubic. */
    private val fall = PathInterpolator(0.55f, 0.055f, 0.675f, 0.19f)

    private var t = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Room for the round stroke ends outside the ring.
        val side = ceil(sizePx + stroke).toInt()
        setMeasuredDimension(side, side)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = sizePx / 2f
        oval.set(cx - r, cy - r, cx + r, cy + r)

        paint.color = ringColor
        canvas.drawCircle(cx, cy, r, paint)

        paint.color = color
        if (t <= 0.9f) {
            // The drop falls, then runs around the ring from the bottom.
            val dy = lerp(-sizePx, 0f, fall.getInterpolation(interval(0.05f, 0.4f)))
            val sweep = lerp(MIN_SWEEP, (PI / 1.13).toFloat(), interval(0.38f, 0.9f))
            canvas.save()
            canvas.translate(0f, dy)
            arc(canvas, (-3 * PI / 2).toFloat(), sweep)
            arc(canvas, (-3 * PI / 2).toFloat(), -sweep)
            canvas.restore()
        } else {
            // The splash at the top.
            val quick = interval(0.9f, 0.96f)
            val slow = interval(0.9f, 1f)
            arc(canvas, (-PI / 4).toFloat(), lerp((-PI / 7.4).toFloat(), (-PI / 4).toFloat(), quick))
            arc(canvas, (-3 * PI / 4).toFloat(), lerp((PI / 7.4).toFloat(), (PI / 4).toFloat(), quick))
            arc(canvas, (-PI / 3.5).toFloat(), lerp((PI / 1.273).toFloat(), (PI / 28).toFloat(), slow))
            arc(canvas, (PI / 0.778).toFloat(), lerp((-PI / 1.273).toFloat(), (-PI / 27).toFloat(), slow))
        }
    }

    /** Angles in radians like Flutter's canvas.drawArc; Android wants degrees. */
    private fun arc(canvas: Canvas, start: Float, sweep: Float) {
        canvas.drawArc(oval, Math.toDegrees(start.toDouble()).toFloat(), Math.toDegrees(sweep.toDouble()).toFloat(), false, paint)
    }

    /** Flutter's Interval(begin, end): 0 before, 1 after, linear between. */
    private fun interval(begin: Float, end: Float): Float = ((t - begin) / (end - begin)).coerceIn(0f, 1f)

    private fun lerp(from: Float, to: Float, f: Float) = from + (to - from) * f

    private companion object {
        /** A sweep this small still draws a round dot (the drop itself). */
        const val MIN_SWEEP = 0.004f
    }
}
