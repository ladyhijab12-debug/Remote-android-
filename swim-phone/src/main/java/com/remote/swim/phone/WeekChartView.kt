package com.remote.swim.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import com.remote.swim.core.Tone
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Metres per week as columns. Weeks that reached the goal are green, as endurance is everywhere else. */
class WeekChartView(context: Context, attrs: AttributeSet?) : ChartView(context, attrs) {
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reached = Paint(Paint.ANTI_ALIAS_FLAG)
    private val goalLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_dim)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
    }
    private val path = Path()

    private var goal = 0

    /** [weeks] goes from the oldest to the week of [now]. */
    fun show(weeks: List<Int>, now: Long, goal: Int) {
        val format = SimpleDateFormat("dd/MM", Locale.US)
        val monday = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7) - 7 * (weeks.size - 1))
        }
        this.goal = goal
        show(weeks.map { format.format(Date(monday.timeInMillis)).also { monday.add(Calendar.DAY_OF_YEAR, 7) } }, weeks)
        contentDescription = names.zip(values).joinToString("، ") { (name, value) -> "أسبوع $name: $value م" }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fun fill(tone: Tone) = LinearGradient(0f, top, 0f, base, tone.ring, null, Shader.TileMode.CLAMP)
        bar.shader = fill(Tone.EASY)
        reached.shader = fill(Tone.ENDURANCE)
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val scale = (base - top) / max(1, max(values.max(), goal))
        val half = min(24 * density, slot * 0.6f) / 2
        val round = 4 * density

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
}
