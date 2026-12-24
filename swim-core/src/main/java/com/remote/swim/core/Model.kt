package com.remote.swim.core

import org.json.JSONArray
import org.json.JSONObject

/** Training intensity. [offsetSec] is added to the CSS pace per 100 m; null means "no target time". */
enum class Zone(val title: String, val offsetSec: Int?) {
    EASY("ساهل", null),
    ENDURANCE("تحمل", 10),
    THRESHOLD("عتبة", 0),
    HARD("قوي", -4),
    SPRINT("سرعة", null),
}

/** `reps × distance`, with [restSec] of rest after every repetition. */
data class SwimSet(
    val label: String,
    val reps: Int,
    val distance: Int,
    val restSec: Int,
    val zone: Zone = Zone.EASY,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("label", label).put("reps", reps).put("distance", distance)
        .put("rest", restSec).put("zone", zone.name)

    companion object {
        fun fromJson(o: JSONObject) = SwimSet(
            label = o.getString("label"),
            reps = o.getInt("reps").coerceIn(1, 100),
            distance = o.getInt("distance").coerceIn(1, 10_000),
            restSec = o.getInt("rest").coerceIn(0, 3600),
            zone = Zone.entries.firstOrNull { it.name == o.optString("zone") } ?: Zone.EASY,
        )
    }
}

/** A workout without sets is a free swim: it runs until the swimmer ends it. */
data class Workout(val name: String, val focus: String, val sets: List<SwimSet>) {
    val isFree: Boolean get() = sets.isEmpty()

    /** Distance as written, before it is rounded to whole lengths. */
    val metres: Int get() = sets.sumOf { it.reps * it.distance }

    /** Distance really swum: every repetition is a whole number of pool lengths. */
    fun totalDistance(pool: Int): Int = sets.sumOf { it.reps * lengthsFor(it.distance, pool) * pool }

    fun toJson(): JSONObject = JSONObject().put("name", name).put("focus", focus)
        .put("sets", JSONArray().also { a -> sets.forEach { a.put(it.toJson()) } })

    companion object {
        val FREE = Workout("سباحة حرة", "عوم على راحتك، اهتزاز فكل 100 م", emptyList())

        fun fromJson(o: JSONObject) = Workout(
            o.getString("name"), o.optString("focus"),
            o.getJSONArray("sets").objects().map(SwimSet::fromJson),
        )
    }
}

/** Everything the phone sends to the watch. [cssSec] is the threshold pace per 100 m, 0 if unknown. */
data class SwimPlan(val pool: Int, val cssSec: Int, val workouts: List<Workout>) {
    fun toJson(): JSONObject = JSONObject().put("pool", pool).put("css", cssSec)
        .put("workouts", JSONArray().also { a -> workouts.forEach { a.put(it.toJson()) } })

    companion object {
        val DEFAULT = SwimPlan(25, 0, Programs.BEGINNER)

        fun fromJson(o: JSONObject) = SwimPlan(
            o.getInt("pool").coerceIn(MIN_POOL, MAX_POOL),
            o.optInt("css"),
            o.getJSONArray("workouts").objects().map(Workout::fromJson),
        )
    }
}

/** One finished repetition. [strokes] is 0 when the watch did not report any. */
data class RepResult(
    val label: String,
    val distance: Int,
    val lengths: Int,
    val timeMs: Long,
    val strokes: Int,
    val targetMs: Long,
) {
    val paceMsPer100: Long get() = if (distance > 0) timeMs * 100 / distance else 0

    /** Seconds plus strokes for one length; null when strokes are unknown. */
    val swolf: Int?
        get() = if (strokes > 0 && lengths > 0) ((timeMs / 1000.0 + strokes) / lengths).toInt() else null

    fun toJson(): JSONObject = JSONObject().put("label", label).put("distance", distance)
        .put("lengths", lengths).put("time", timeMs).put("strokes", strokes).put("target", targetMs)

    companion object {
        fun fromJson(o: JSONObject) = RepResult(
            o.getString("label"), o.getInt("distance"), o.getInt("lengths"),
            o.getLong("time"), o.optInt("strokes"), o.optLong("target"),
        )
    }
}

data class SwimResult(
    val startedAt: Long,
    val name: String,
    val pool: Int,
    val durationMs: Long,
    val avgHr: Int,
    val maxHr: Int,
    val reps: List<RepResult>,
) {
    /** The start time identifies a session on both devices. */
    val id: String get() = startedAt.toString()
    val distance: Int get() = reps.sumOf { it.distance }
    val swimMs: Long get() = reps.sumOf { it.timeMs }
    val paceMsPer100: Long get() = if (distance > 0) swimMs * 100 / distance else 0

    /** Over all lengths with known strokes. */
    val swolf: Int?
        get() = reps.filter { it.swolf != null }.takeIf { it.isNotEmpty() }
            ?.let { known -> (known.sumOf { it.timeMs / 1000.0 + it.strokes } / known.sumOf { it.lengths }).toInt() }

    fun toJson(): JSONObject = JSONObject().put("startedAt", startedAt).put("name", name)
        .put("pool", pool).put("duration", durationMs).put("avgHr", avgHr).put("maxHr", maxHr)
        .put("reps", JSONArray().also { a -> reps.forEach { a.put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject) = SwimResult(
            o.getLong("startedAt"), o.getString("name"), o.getInt("pool"), o.getLong("duration"),
            o.optInt("avgHr"), o.optInt("maxHr"),
            o.getJSONArray("reps").objects().map(RepResult::fromJson),
        )
    }
}

const val MIN_POOL = 10
const val MAX_POOL = 100

/** Data Layer paths shared by the two apps. */
object Sync {
    const val PLAN_PATH = "/swim/plan"
    const val RESULT_PREFIX = "/swim/result/"
    const val KEY_JSON = "json"
    const val WATCH_CAPABILITY = "swim_watch"
}

fun lengthsFor(distance: Int, pool: Int): Int = maxOf(1, (distance + pool - 1) / pool)

/** Critical swim speed as seconds per 100 m from all-out 400 m and 200 m times; null if they make no sense. */
fun cssPace(t400Sec: Int, t200Sec: Int): Int? {
    // 400 m can not be swum at a faster pace than an all-out 200 m.
    if (t200Sec <= 0 || t400Sec < 2 * t200Sec) return null
    return (t400Sec - t200Sec + 1) / 2
}

fun formatTime(ms: Long): String {
    val s = maxOf(0, ms) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(java.util.Locale.US, s / 3600, s / 60 % 60, s % 60)
    else "%d:%02d".format(java.util.Locale.US, s / 60, s % 60)
}

/** Parses "6:40" or plain seconds; null when it is not a time. */
fun parseTime(text: String): Int? {
    val parts = text.trim().split(":").map { it.toIntOrNull() ?: return null }
    if (parts.any { it < 0 }) return null
    return when (parts.size) {
        1 -> parts[0]
        2 -> if (parts[1] < 60) parts[0] * 60 + parts[1] else null
        else -> null
    }
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
