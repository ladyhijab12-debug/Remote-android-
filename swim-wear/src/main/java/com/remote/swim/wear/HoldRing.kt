package com.remote.swim.wear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View

/** Fills a ring along the edge while a finger rests on the glass, so that the wait is visible. */
class HoldRing(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.brand)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 6 * resources.displayMetrics.density
    }
    private var startedAt = 0L
    private var durationMs = 0L

    fun start(durationMs: Long) {
        this.durationMs = durationMs
        startedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    fun stop() {
        durationMs = 0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (durationMs == 0L) return
        val part = ((SystemClock.uptimeMillis() - startedAt).toFloat() / durationMs).coerceIn(0f, 1f)
        val inset = paint.strokeWidth
        canvas.drawArc(inset, inset, width - inset, height - inset, -90f, 360 * part, false, paint)
        if (part < 1) postInvalidateOnAnimation()
    }
}
