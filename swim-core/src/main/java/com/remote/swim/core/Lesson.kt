package com.remote.swim.core

/**
 * One part of an explanation: while the swimmer shows the [move], the [lines] are read out one after the other.
 * [set] is the exercise of the workout that it is about, null for the start.
 */
class Scene(val set: Int?, val move: Move, val title: String, val lines: List<String>)

/** Explains a workout exercise by exercise, in short sentences that can be read or heard. */
object Lesson {
    fun of(workout: Workout, pool: Int, cssSec: Int = 0): List<Scene> {
        val moves = workout.sets.map(Move::of)
        val exercises = workout.sets.mapIndexed { i, set ->
            Scene(i, moves[i], "${set.reps} × ${set.distance} م ${set.label}", buildList {
                val lengths = lengths(lengthsFor(set.distance, pool))
                add(
                    "التمرين ${i + 1}: ${moves[i].title}. " +
                        if (set.reps == 1) "${set.distance} متر، يعني $lengths." else "${times(set.reps)} ديال ${set.distance} متر، كل وحدة $lengths."
                )
                val first = moves.indexOf(moves[i])
                if (first < i) add("نفس الحركة ديال التمرين ${first + 1}.")
                else {
                    add(moves[i].how)
                    add(feel(moves[i]))
                }
                val offset = set.zone.offsetSec.takeIf { moves[i] != Move.TEST }
                if (cssSec > 0 && offset != null) add(
                    "الوقت المستهدف${if (set.reps > 1) " فكل وحدة" else ""}: ${formatTime((cssSec + offset) * 10L * lengthsFor(set.distance, pool) * pool)}."
                )
                if (set.restSec > 0) add(if (set.reps == 1) "من بعد رتاح ${duration(set.restSec)}." else "رتاح ${duration(set.restSec)} من بعد كل وحدة.")
            })
        }
        val main = workout.sets.indices.maxByOrNull { workout.sets[it].reps * workout.sets[it].distance }
        return listOf(Scene(null, main?.let(moves::get) ?: Move.FREE, workout.name, listOfNotNull(
            MonthPlan.about(workout.name),
            "فيها ${count(moves.size, "تمرين", "تمارين")}: ${workout.totalDistance(pool)} متر، تقريبا ${count(minutes(workout, cssSec), "دقيقة", "دقايق")}.",
            workout.focus.trim().trimEnd('.').takeIf { it.isNotEmpty() }?.let { "ركز اليوم على حاجة وحدة: $it." },
        ))) + exercises
    }

    /** For an exercise alone. */
    fun of(move: Move, title: String): List<Scene> = listOf(Scene(null, move, title, listOf(move.how, feel(move))))

    private fun feel(move: Move) = "المهم: ${move.feel}."

    fun minutes(workout: Workout, cssSec: Int): Int = (workout.estimateSec(planPace(cssSec)) + 30) / 60

    private fun times(n: Int) = count(n, "مرة", "مرات")
    private fun lengths(n: Int) = count(n, "طول", "أطوال")

    /** A number with its noun, as it is said: one, two, a few, many. */
    private fun count(n: Int, one: String, few: String) = when (n) {
        1 -> if (one.endsWith("ة")) "$one وحدة" else "$one واحد"
        2 -> "جوج $few"
        in 3..10 -> "$n $few"
        else -> "$n $one"
    }

    private fun duration(sec: Int): String {
        val min = sec / 60
        val rest = sec % 60
        val minutes = if (min == 1) "دقيقة" else count(min, "دقيقة", "دقايق")
        val seconds = count(rest, "ثانية", "ثواني")
        return when {
            min == 0 -> seconds
            rest == 0 -> minutes
            rest == 30 -> "$minutes ونص"
            else -> "$minutes و$seconds"
        }
    }

    private val TIME = Regex("""(\d+):(\d\d)""")

    /** The [line] for the voice: times in words. */
    fun speech(line: String): String = line.replace(TIME) { duration(it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()) }

    /** How long a [line] has to stay when nobody reads it out. */
    fun readMs(line: String): Long = 1200L + 380 * line.split(' ').size
}
