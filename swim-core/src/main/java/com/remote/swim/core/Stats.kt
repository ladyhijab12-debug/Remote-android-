package com.remote.swim.core

import java.util.Calendar

/** Earned as soon as [done] reaches [goal]. */
data class Badge(val name: String, val done: Int, val goal: Int) {
    val earned: Boolean get() = done >= goal
}

/** Swims added up. */
data class Total(val metres: Int = 0, val swims: Int = 0, val minutes: Int = 0) {
    operator fun plus(other: Total) = Total(metres + other.metres, swims + other.swims, minutes + other.minutes)
}

data class SwimRecord(val distance: Int, val timeMs: Long, val startedAt: Long)

/** Numbers over many sessions, for the phone. */
object Stats {
    private val DISTANCES = listOf(50, 100, 200, 400, 1000)
    private val STEPS = generateSequence(1) { it * 60 }.flatMap { s -> listOf(1, 2, 5, 10, 15, 30).map { it * s } }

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

    private fun weeksSinceFirst(results: List<SwimResult>, now: Long): List<Int> {
        val first = results.minOfOrNull { it.startedAt } ?: return emptyList()
        return weeks(results, now, ((now - first) / (7 * 24 * 3600_000L)).toInt().coerceIn(0, 5000) + 2)
    }

    /** Weeks in a row with a swim up to now. The running week does not break the row while it is still empty. */
    fun streak(results: List<SwimResult>, now: Long): Int {
        val weeks = weeksSinceFirst(results, now)
        return (if (weeks.lastOrNull() == 0) weeks.dropLast(1) else weeks).takeLastWhile { it > 0 }.size
    }

    fun total(swims: List<SwimResult>) =
        Total(swims.sumOf { it.distance }, swims.size, (swims.sumOf { it.durationMs } / 60_000).toInt())

    /** The [total] may know of more swims than there are [results]. */
    fun badges(results: List<SwimResult>, now: Long, total: Total = total(results)): List<Badge> {
        var run = 0
        val longest = weeksSinceFirst(results, now).maxOfOrNull { run = if (it > 0) run + 1 else 0; run } ?: 0
        val best = results.maxOfOrNull { it.distance } ?: 0
        val km = total.metres / 1000
        return listOf(
            Badge("أول حصة", total.swims, 1),
            Badge("10 حصص", total.swims, 10),
            Badge("1000 م فحصة وحدة", best, 1000),
            Badge("2000 م فحصة وحدة", best, 2000),
            Badge("4 أسابيع متتابعة", longest, 4),
            Badge("10 كلم فالمجموع", km, 10),
            Badge("50 كلم فالمجموع", km, 50),
        )
    }

    /** The last time that the same workout, or the same kind of session of a month, was swum before [result]. */
    fun previous(results: List<SwimResult>, result: SwimResult): SwimResult? =
        results.filter {
            it.startedAt < result.startedAt && it.pool == result.pool && it.distance > 0 &&
                MonthPlan.kind(it.name) == MonthPlan.kind(result.name)
        }.maxByOrNull { it.startedAt }

    /** The latest sessions that can be compared, oldest first: one pool, and long enough to say something. */
    fun comparable(results: List<SwimResult>, count: Int): List<SwimResult> {
        val fit = results.filter { r -> r.distance >= 200 && r.reps.all(::plausible) }.sortedBy { it.startedAt }
        return fit.filter { it.pool == fit.last().pool }.takeLast(count)
    }

    /** Two to four round values that enclose [values], for the lines of a chart. */
    fun ticks(values: List<Int>): List<Int> {
        val low = values.min()
        val high = values.max().coerceAtLeast(low + 1)
        val step = STEPS.first { (high + it - 1) / it - low / it <= 3 }
        return (low / step..(high + step - 1) / step).map { it * step }
    }

    /** Faster than the world record means that the button was pressed by mistake. */
    private fun plausible(r: RepResult) = r.timeMs >= r.distance * 400L
}
