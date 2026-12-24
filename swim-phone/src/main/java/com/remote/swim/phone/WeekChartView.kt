package com.remote.swim.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.remote.swim.core.Tone
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Metres per week as columns, this week on the left as Arabic reads. A tap shows the number of a week.
 * Weeks that reached the goal are green, as endurance is everywhere else.
 */
class WeekChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val top = 26 * density
    private val base get() = height - 22 * density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reached = Paint(Paint.ANTI_ALIAS_FLAG)
    private val axis = Paint().apply {
        color = context.getColor(R.color.text_dim)
        alpha = 90
        strokeWidth = density
    }
    private val goalLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_dim)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()

    private var values = emptyList<Int>()
    private var names = emptyList<String>()
    private var goal = 0

    var selected = -1
        private set

    /** [weeks] goes from the oldest to the week of [now]. */
    fun show(weeks: List<Int>, now: Long, goal: Int) {
        val format = SimpleDateFormat("dd/MM", Locale.US)
        val monday = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7) - 7 * (weeks.size - 1))
        }
        names = weeks.map { format.format(Date(monday.timeInMillis)).also { monday.add(Calendar.DAY_OF_YEAR, 7) } }
        values = weeks
        this.goal = goal
        selected = weeks.lastIndex
        contentDescription = names.zip(values).joinToString("، ") { (name, value) -> "أسبوع $name: $value م" }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fun fill(tone: Tone) = LinearGradient(0f, top, 0f, base, tone.ring, null, Shader.TileMode.CLAMP)
        bar.shader = fill(Tone.EASY)
        reached.shader = fill(Tone.ENDURANCE)
    }

    @SuppressLint("ClickableViewAccessibility") // Every number is in the content description.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (values.isEmpty() || event.actionMasked != MotionEvent.ACTION_DOWN) return super.onTouchEvent(event)
        val column = (event.x / (width.toFloat() / values.size)).toInt().coerceIn(values.indices)
        selected = values.lastIndex - column
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val scale = (base - top) / max(1, max(values.max(), goal))
        val slot = width.toFloat() / values.size
        val half = min(24 * density, slot * 0.6f) / 2
        val round = 4 * density

        fun centre(i: Int) = (values.lastIndex - i + 0.5f) * slot
        values.forEachIndexed { i, value ->
            val x = centre(i)
            if (value > 0) {
                val y = base - max(value * scale, 2 * density)
                val r = min(round, base - y)
                path.reset()
                path.addRoundRect(x - half, y, x + half, base, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
                canvas.drawPath(path, if (goal > 0 && value >= goal) reached else bar)
            }
            text(canvas, names[i], x, height - 5 * density, i == selected)
        }
        canvas.drawLine(0f, base, width.toFloat(), base, axis)

        val chosen = base - values[selected] * scale - 6 * density
        if (goal > 0) {
            val y = base - goal * scale
            path.reset()
            path.moveTo(0f, y)
            path.lineTo(width.toFloat(), y)
            canvas.drawPath(path, goalLine)
            // Above its line at the oldest week, unless the number of the chosen week is already there.
            val name = "الهدف $goal"
            val space = label.measureText(name) / 2
            val near = centre(selected) > width - 2 * space - half - 12 * density && chosen in y - 24 * density..y + 4 * density
            text(canvas, name, if (near) space else width - space, y - 6 * density, false)
        }
        text(canvas, "${values[selected]} م", centre(selected), chosen, true, halo = true)
    }

    private fun text(canvas: Canvas, text: String, x: Float, y: Float, strong: Boolean, halo: Boolean = false) {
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
