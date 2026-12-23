package com.remote.swim.core

import java.util.Calendar

data class SwimRecord(val distance: Int, val timeMs: Long, val startedAt: Long)

/** Numbers over many sessions, for the phone. */
object Stats {
    private val DISTANCES = listOf(50, 100, 200, 400, 1000)

    /** Best repetition over each usual distance that was swum at least once. */
    fun records(results: List<SwimResult>): List<SwimRecord> = DISTANCES.mapNotNull { d ->
        results.flatMap { r -> r.reps.filter { it.distance == d && plausible(it) }.map { SwimRecord(d, it.timeMs, r.startedAt) } }
            .minByOrNull { it.timeMs }
    }

    /** Metres per week, oldest first; the last entry is the week of [now]. Weeks start on Monday. */
    fun weeks(results: List<SwimResult>, now: Long, count: Int): List<Int> {
        val start = Calendar.getInstance().apply {
            timeInMillis = now
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7))
        }
        // Calendar steps instead of fixed milliseconds: weeks with a clock change are not 168 hours long.
        val totals = MutableList(count) { 0 }
        var end = Long.MAX_VALUE
        for (i in count - 1 downTo 0) {
            val from = start.timeInMillis
            totals[i] = results.filter { it.startedAt in from until end }.sumOf { it.distance }
            end = from
            start.add(Calendar.DAY_OF_YEAR, -7)
        }
        return totals
    }

    /** Faster than the world record means that the button was pressed by mistake. */
    private fun plausible(r: RepResult) = r.timeMs >= r.distance * 400L
}
