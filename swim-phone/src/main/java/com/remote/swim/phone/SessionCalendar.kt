package com.remote.swim.phone

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.remote.swim.core.Tone
import com.remote.swim.phone.databinding.ViewCalendarBinding
import java.time.LocalDate
import java.time.YearMonth

/** One month with the days that were swum and the days on which a session comes. */
class SessionCalendar(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    /** A full circle is a swim, an empty one a session that comes. [say] is for those who listen to the screen. */
    class Mark(val tone: Tone, val done: Boolean, val say: String, val open: () -> Unit)

    private val ui = ViewCalendarBinding.inflate(LayoutInflater.from(context), this)
    private var month = YearMonth.from(today())

    var marks: Map<LocalDate, Mark> = emptyMap()
        set(value) {
            field = value
            render()
        }

    init {
        ui.calendarPrevious.setOnClickListener { turn(-1) }
        ui.calendarNext.setOnClickListener { turn(1) }
        ui.calendarLegend.text = SpannableStringBuilder().colored("●", Tone.ENDURANCE.dot).append(" درتيها        ")
            .colored("○", Tone.ENDURANCE.dot).append(" الجاية")
    }

    private fun turn(months: Long) {
        month = month.plusMonths(months)
        render()
    }

    private fun render() {
        ui.calendarTitle.text = month.said()
        ui.calendarWeeks.removeAllViews()
        week { day -> cell(WEEK_DAYS[day]).setTextColor(context.getColor(R.color.text_dim)) }
        // The week starts on Monday.
        var date = month.atDay(1).let { it.minusDays(it.dayOfWeek.ordinal.toLong()) }
        while (date <= month.atEndOfMonth()) {
            val monday = date
            week { day -> day(monday.plusDays(day.toLong())) }
            date = date.plusDays(7)
        }
    }

    private fun week(fill: LinearLayout.(Int) -> Unit) {
        val row = LinearLayout(context)
        ui.calendarWeeks.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        repeat(7) { row.fill(it) }
    }

    private fun LinearLayout.day(date: LocalDate) {
        if (YearMonth.from(date) != month) return cell("").run {}
        val cell = cell("${date.dayOfMonth}")
        val mark = marks[date]
        if (date == today()) {
            cell.setTextColor(context.getColor(R.color.brand))
            cell.paint.isFakeBoldText = true
        }
        if (mark == null) return
        if (mark.done) cell.paintMark(mark.tone, "${date.dayOfMonth}")
        else cell.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), mark.tone.dot)
        }
        (cell.parent as FrameLayout).run {
            contentDescription = "${date.short()}، ${mark.say}"
            setOnClickListener { mark.open() }
        }
    }

    private fun LinearLayout.cell(text: String): TextView {
        val cell = TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            includeFontPadding = false
            textSize = 14f
            setTextColor(context.getColor(R.color.text))
        }
        val frame = FrameLayout(context)
        frame.addView(cell, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
        addView(frame, LinearLayout.LayoutParams(0, dp(42), 1f))
        return cell
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private companion object {
        val WEEK_DAYS = listOf("ن", "ث", "ر", "خ", "ج", "س", "ح")
    }
}
