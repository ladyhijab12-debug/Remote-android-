package com.remote.swim.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import com.remote.swim.core.Stats
import kotlin.math.abs

/** A measure that is better when it is lower, over several sessions as a line that goes up when the swimmer improves. */
class TrendChartView(context: Context, attrs: AttributeSet?) : ChartView(context, attrs) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.distance)
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var ticks = emptyList<Int>()
    private var write: (Int) -> String = Int::toString

    override val margin = 38 * density

    fun show(names: List<String>, values: List<Int>, write: (Int) -> String) {
        this.write = write
        ticks = Stats.ticks(values)
        show(names, values)
        contentDescription = names.zip(values).joinToString("، ") { (name, value) -> "$name: ${write(value)}" }
    }

    override fun onDraw(canvas: Canvas) {
        if (values.isEmpty()) return
        val floor = base - 8 * density
        fun y(value: Int) = top + (value - ticks.first()) * (floor - top) / (ticks.last() - ticks.first())

        for (tick in ticks) {
            canvas.drawLine(0f, y(tick), width - margin, y(tick), axis)
            text(canvas, write(tick), width - margin / 2 + 4 * density, y(tick) + 4 * density, false)
        }
        path.reset()
        values.forEachIndexed { i, value -> if (i == 0) path.moveTo(centre(i), y(value)) else path.lineTo(centre(i), y(value)) }
        canvas.drawPath(path, line)
        values.forEachIndexed { i, value ->
            val radius = (if (i == selected) 6 else 4) * density
            dot.color = context.getColor(R.color.surface)
            canvas.drawCircle(centre(i), y(value), radius + 2 * density, dot)
            dot.color = line.color
            canvas.drawCircle(centre(i), y(value), radius, dot)
        }

        // The dates at both ends, unless the chosen one needs their place.
        val room = label.measureText(names[selected]) + 6 * density
        for (i in setOf(0, values.lastIndex)) {
            if (abs(centre(i) - centre(selected)) >= room) text(canvas, names[i], centre(i), height - 5 * density, false)
        }
        text(canvas, names[selected], centre(selected), height - 5 * density, true)
        text(canvas, write(values[selected]), centre(selected), y(values[selected]) - 11 * density, true, halo = true)
    }
}
