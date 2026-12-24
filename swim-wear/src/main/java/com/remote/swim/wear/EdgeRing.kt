package com.remote.swim.wear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.remote.swim.core.Tone

/**
 * The coloured ring along the edge: how much of the repetition is swum or how much rest is left.
 * While a finger rests on the glass a white ring fills on top of it, so that the wait is visible.
 */
class EdgeRing(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val stroke = 5 * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = stroke
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = context.getColor(R.color.surface)
    }
    private val hold = Paint(paint).apply { color = Color.WHITE }
    private var holdSince = 0L
    private var holdMs = 0L
    private var tone: Tone? = null

    var progress = 0f
        private set

    /** Null [tone] hides the ring. */
    fun show(tone: Tone?, progress: Float) {
        val part = progress.coerceIn(0f, 1f)
        if (tone == this.tone && part == this.progress) return
        if (tone != this.tone) paint.shader = null
        this.tone = tone
        this.progress = part
        invalidate()
    }

    fun startHold(durationMs: Long) {
        holdMs = durationMs
        holdSince = SystemClock.uptimeMillis()
        invalidate()
    }

    fun stopHold() {
        holdMs = 0
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        paint.shader = null
    }

    override fun onDraw(canvas: Canvas) {
        tone?.let {
            if (paint.shader == null) paint.shader = sweep(it)
            arc(canvas, 1f, track)
            if (progress > 0) arc(canvas, progress, paint)
        }
        if (holdMs == 0L) return
        val part = ((SystemClock.uptimeMillis() - holdSince).toFloat() / holdMs).coerceIn(0f, 1f)
        arc(canvas, part, hold)
        if (part < 1) postInvalidateOnAnimation()
    }

    private fun arc(canvas: Canvas, part: Float, paint: Paint) =
        canvas.drawArc(stroke, stroke, width - stroke, height - stroke, -90f, 360 * part, false, paint)

    /** Starts a little before the top, where the round end of the line begins. */
    private fun sweep(tone: Tone) = SweepGradient(width / 2f, height / 2f, tone.ring, null).apply {
        setLocalMatrix(Matrix().apply { setRotate(-95f, width / 2f, height / 2f) })
    }
}
