package com.remote.swim.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/** One value in each slot, the newest on the left as Arabic reads. A tap chooses the value to show as a number. */
abstract class ChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    protected val density = resources.displayMetrics.density
    protected val top = 26 * density
    protected val base get() = height - 22 * density
    protected val axis = Paint().apply {
        color = context.getColor(R.color.text_dim)
        alpha = 90
        strokeWidth = density
    }
    protected val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }

    protected var values = emptyList<Int>()
    protected var names = emptyList<String>()

    /** Free room on the right, for the numbers of the lines. */
    protected open val margin = 0f

    protected val slot get() = (width - margin) / values.size

    var selected = -1
        private set

    /** From the oldest to the newest. */
    protected fun show(names: List<String>, values: List<Int>) {
        this.names = names
        this.values = values
        selected = values.lastIndex
        invalidate()
    }

    protected fun centre(i: Int) = (values.lastIndex - i + 0.5f) * slot

    @SuppressLint("ClickableViewAccessibility") // Every number is in the content description.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (values.isEmpty() || event.actionMasked != MotionEvent.ACTION_DOWN) return super.onTouchEvent(event)
        selected = values.lastIndex - (event.x / slot).toInt().coerceIn(values.indices)
        invalidate()
        return true
    }

    protected fun text(canvas: Canvas, text: String, x: Float, y: Float, strong: Boolean, halo: Boolean = false) {
        label.isFakeBoldText = strong
        val half = label.measureText(text) / 2
        val at = x.coerceIn(half, max(half, width - half))
        if (halo) {
            label.style = Paint.Style.STROKE
            label.strokeWidth = 4 * density
            label.color = context.getColor(R.color.surface)
            canvas.drawText(text, at, y, label)
            label.style = Paint.Style.FILL
        }
        label.color = context.getColor(if (strong) R.color.text else R.color.text_dim)
        canvas.drawText(text, at, y, label)
    }
}
