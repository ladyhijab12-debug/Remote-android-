package com.remote.swim.core

import com.remote.swim.core.Zone.*
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A month of four sessions a week, between endurance and easy aerobic swimming. Every week has technique,
 * endurance, one faster session and one long swim, so that it stays balanced, but no two sessions are alike.
 * The distance grows for three weeks, the fourth is light and ends with the CSS test. A new round starts with
 * other variants.
 */
object MonthPlan {
    const val WEEK = 4
    const val SIZE = 4 * WEEK
    private const val TEST_NAME = "اختبار"
    private const val TEST_400 = "اختبار 400"
    private const val TEST_200 = "اختبار 200"
    private val NUMBER = Regex("""^(\d{1,2})/$SIZE """)

    /** Up to 2.4 a month had 30 sessions; their results are still there. */
    private val ANY_NUMBER = Regex("""^\d{1,2}/(?:$SIZE|30) """)

    enum class Level(val factor: Double) { LIGHT(0.6), MEDIUM(1.0), STRONG(1.35) }

    private class Kind(val name: String, val metres: Int, val about: String, vararg val variants: Workout)

    private fun swim(focus: String, vararg sets: SwimSet) = Workout("", focus, sets.toList())
    private fun warm(distance: Int = 300) = SwimSet("إحماء ساهل", 1, distance, 30)
    private fun cool(distance: Int = 200) = SwimSet("تهدئة", 1, distance, 0)
    private fun build(reps: Int = 4) = SwimSet("تصاعدي", reps, 50, 20)

    private val TECHNIQUE = Kind("تقنية", 2000, "هاد الحصة للتقنية: ما كاينش الزربة، المهم الحركة تكون نقية.",
        swim("مد اليد مزيان قبل ما تسحب", warm(), SwimSet("Catch-up", 6, 50, 20), SwimSet("6 ركلات وبدّل", 4, 50, 20), SwimSet("حرة هادية", 10, 100, 20, ENDURANCE), cool()),
        swim("جر الما بالساعد كامل", warm(), SwimSet("Fist: قبضة", 6, 50, 20), SwimSet("Sculling", 4, 50, 20), SwimSet("حرة طويلة", 5, 200, 20, ENDURANCE), cool()),
        swim("تنفس بحال بحال فالجوج جناب", warm(), SwimSet("نفس كل 3 ضربات", 6, 50, 20), SwimSet("يد وحدة", 4, 50, 20), SwimSet("حرة: زلق كثر", 20, 50, 15, ENDURANCE), cool()),
        swim("نقص الضربات فكل طول", warm(), SwimSet("نقص الضربات", 6, 50, 20), SwimSet("زفير تحت الما", 4, 50, 20), SwimSet("حرة هادية", 7, 150, 20, ENDURANCE), cool()),
    )
    private val BACK = Kind("ظهر ورجلين", 2000, "هاد الحصة للظهر والرجلين: الكتاف كيرتاحو والرجلين كيتقواو.",
        swim("الصبع الصغير كيدخل هو الأول", warm(), SwimSet("رجلين على الظهر", 6, 50, 15), SwimSet("ظهر عادي", 16, 50, 15, ENDURANCE), SwimSet("حرة هادية", 4, 100, 15), cool()),
        swim("دور الجسم من جنب لجنب", warm(), SwimSet("ظهر 6-3-6", 6, 50, 20), SwimSet("ظهر ثابت", 9, 100, 20, ENDURANCE), SwimSet("رجلين بالطوافة", 6, 50, 15), cool()),
        swim("خط واحد من الصباع حتى للرجلين", warm(), SwimSet("رجلين على الجنب", 6, 50, 15), SwimSet("ظهر ومن بعد حرة", 10, 100, 20, ENDURANCE), SwimSet("صدر ساهل", 4, 50, 20), cool()),
        swim("جر الما حتى للفخذ", warm(), SwimSet("رجلين على الظهر", 8, 50, 15), SwimSet("ظهر طويل", 6, 150, 20, ENDURANCE), SwimSet("ظهر: كاس", 4, 50, 20), cool()),
    )
    private val STEADY = Kind("تحمل", 2400, "هاد الحصة للتحمل: وتيرة وحدة تقدر تكمل بها من الأول حتى للآخر.",
        swim("نفس الوقت فكل تكرار", warm(), build(), SwimSet("تحمل ثابت", 17, 100, 15, ENDURANCE), cool()),
        swim("بدا بشوية وسالي أقوى", warm(), build(6), SwimSet("تحمل تصاعدي", 8, 200, 20, ENDURANCE), cool()),
        swim("خلي النفس مرتاح من الأول حتى للآخر", warm(), SwimSet("رجلين بالطوافة", 6, 50, 20), SwimSet("تحمل طويل", 4, 400, 30, ENDURANCE), cool()),
        swim("ما ترفعش الراس ملي تعيا", warm(), SwimSet("Catch-up", 4, 50, 20), SwimSet("تحمل ثابت", 6, 300, 25, ENDURANCE), cool()),
    )
    private val THRESHOLD_DAY = Kind("عتبة", 2200, "هاد الحصة للعتبة: وتيرة صعيبة شوية، باش تولي تعوم أسرع بلا ما تعيا.",
        swim("آخر تكرار بوقت الأول", warm(), build(), SwimSet("وتيرة CSS", 10, 100, 15, THRESHOLD), SwimSet("هوائي ساهل", 5, 100, 15, ENDURANCE), cool()),
        swim("ما تزربش فالأول", warm(), build(), SwimSet("وتيرة CSS", 20, 50, 10, THRESHOLD), SwimSet("ظهر ساهل", 10, 50, 15), cool()),
        swim("شد نفس الضربة ملي تعيا", warm(), build(6), SwimSet("وتيرة CSS", 5, 200, 20, THRESHOLD), SwimSet("هوائي ساهل", 2, 200, 20, ENDURANCE), cool()),
        swim("زفير كامل باش يرجع النفس", warm(), build(), SwimSet("وتيرة CSS", 7, 150, 20, THRESHOLD), SwimSet("صدر ومن بعد حرة", 4, 100, 15), cool()),
    )
    private val SPEED = Kind("هوائي وسرعة", 2100, "هاد الحصة فيها السرعة والهوائي: شوية ديال العوم السريع، والباقي ساهل.",
        swim("السرعة من طول الضربة ماشي من الزربة", warm(), SwimSet("سرعة", 6, 50, 45, SPRINT), SwimSet("هوائي ساهل", 11, 100, 15, ENDURANCE), SwimSet("رجلين بالطوافة", 4, 50, 15), cool()),
        swim("دفع مزيان من الحيط", warm(), SwimSet("قوي", 6, 50, 30, HARD), SwimSet("هوائي ساهل", 5, 200, 15, ENDURANCE), SwimSet("ظهر ساهل", 6, 50, 15), cool()),
        swim("الرجلين هما اللي كيزيدو السرعة", warm(), SwimSet("قوي", 4, 100, 45, HARD), SwimSet("هوائي ساهل", 20, 50, 10, ENDURANCE), SwimSet("رجلين على الجنب", 4, 50, 15), cool()),
        swim("كل واحدة أسرع من اللي قبل", warm(), SwimSet("كل مرة أسرع", 8, 50, 30, HARD), SwimSet("هوائي ساهل", 8, 150, 15, ENDURANCE), cool()),
    )
    private val LONG = Kind("هوائي طويل", 2600, "هاد الحصة طويلة وساهلة: مسافة كبيرة بلا ما تهلك راسك.",
        swim("وتيرة تقدر تهضر فيها", warm(200), SwimSet("هوائي طويل", 6, 400, 30, ENDURANCE), cool(100)),
        swim("حافظ على نفس عدد الضربات", warm(200), SwimSet("هوائي مستمر", 12, 200, 15, ENDURANCE), cool(100)),
        swim("كتاف مرخيين", warm(200), SwimSet("هوائي", 23, 100, 10, ENDURANCE), cool(100)),
        swim("سالي مرتاح، ماشي مهلوك", warm(200), SwimSet("هوائي طويل", 8, 300, 25, ENDURANCE), cool(100)),
    )

    /** How much of its usual distance a week has, and its sessions. The test is the last one of the month. */
    private val WEEKS = listOf(
        1.0 to listOf(TECHNIQUE, STEADY, THRESHOLD_DAY, LONG),
        1.08 to listOf(BACK, STEADY, SPEED, LONG),
        1.16 to listOf(TECHNIQUE, STEADY, THRESHOLD_DAY, LONG),
        0.7 to listOf(BACK, STEADY, SPEED),
    )

    private val TEST = swim("400 و200 بكل جهدك وبوقت ثابت: منهم كتخرج الوتيرة ديالك", warm(400), SwimSet("تصاعدي", 4, 50, 60),
        SwimSet(TEST_400, 1, 400, 600, HARD), SwimSet(TEST_200, 1, 200, 60, HARD), cool())

    /** [round] counts the months from 0. */
    fun sessions(level: Level, round: Int = 0): List<Workout> {
        val all = WEEKS.flatMap { it.second }
        val seen = mutableMapOf<Kind, Int>()
        val weeks = WEEKS.flatMap { (growth, kinds) ->
            // What rounding to whole repetitions takes from a session goes to the next one of the same week.
            var carry = 0.0
            kinds.map { kind ->
                val size = kind.variants.size
                val turn = seen.merge(kind, 1, Int::plus)!! - 1
                // The next month goes on with the variants that this one did not have, or else starts one later.
                val variant = kind.variants[(turn + round * (all.count { it == kind } % size).coerceAtLeast(1)) % size]
                val target = kind.metres * level.factor * growth + carry
                fit(kind, variant, level.factor * growth, target).also { carry = target - it.metres }
            }
        }
        return (weeks + TEST.copy(name = TEST_NAME)).mapIndexed { i, w -> w.copy(name = "${i + 1}/$SIZE ${w.name}") }
    }

    /** The number of the session, or null for a workout that is not from a month. */
    fun number(name: String): Int? = NUMBER.find(name)?.groupValues?.get(1)?.toInt()

    /** The name without the number: the same every week. */
    fun kind(name: String): String = name.replace(ANY_NUMBER, "")

    /** What a session of the month is good for, null for another workout. */
    fun about(name: String): String? = if (!ANY_NUMBER.containsMatchIn(name)) null else kind(name).let { kind ->
        WEEKS.flatMap { it.second }.firstOrNull { it.name == kind }?.about ?: "اليوم الاختبار: منو كنعرفو الوتيرة ديالك.".takeIf { kind == TEST_NAME }
    }

    /** Threshold pace from the test session, null when [result] is another one or the times make no sense. */
    fun testPace(result: SwimResult): Int? {
        fun seconds(label: String) = result.reps.firstOrNull { it.label == label }?.let { (it.timeMs / 1000).toInt() }
        return cssPace(seconds(TEST_400) ?: return null, seconds(TEST_200) ?: return null)
    }

    /** The whole session grows by [scale]. The main set then goes up to [metres], and the warm-up takes what is left. */
    private fun fit(kind: Kind, base: Workout, scale: Double, metres: Double): Workout {
        fun hundreds(distance: Double) = (distance / 100).roundToInt() * 100
        val sets = base.sets.mapIndexed { i, s ->
            if (s.reps > 1) s.copy(reps = maxOf(2, (s.reps * scale).roundToInt()))
            else s.copy(distance = maxOf(if (i == 0) 200 else 100, hundreds(s.distance * scale)))
        }.toMutableList()
        fun left() = metres - sets.sumOf { it.reps * it.distance }
        val main = sets.indices.maxByOrNull { sets[it].reps * sets[it].distance }!!
        sets[main] = sets[main].let { it.copy(reps = (it.reps + floor(left() / it.distance + 0.4).toInt()).coerceAtLeast(2)) }
        sets[0] = sets[0].let { it.copy(distance = it.distance + hundreds(left()).coerceAtLeast(0)) }
        return base.copy(name = kind.name, sets = sets)
    }
}

/** A month that is running since [startedAt]. [marked] are the sessions that the user ticked off by hand, and when. */
data class Month(val level: MonthPlan.Level, val round: Int, val startedAt: Long, val marked: Map<Int, Long> = emptyMap()) {
    val sessions: List<Workout> = MonthPlan.sessions(level, round)

    /** The sessions that the watch recorded, at least for the larger part, by number. */
    fun swum(results: List<SwimResult>): Map<Int, SwimResult> = results.filter { r ->
        val session = MonthPlan.number(r.name)?.let { sessions.getOrNull(it - 1) }
        r.startedAt >= startedAt && session != null && r.distance * 2 >= session.metres
    }.sortedBy { it.startedAt }.associateBy { MonthPlan.number(it.name)!! }

    fun done(results: List<SwimResult>): Set<Int> = marked.keys + swum(results).keys

    private fun left(results: List<SwimResult>): List<Int> = done(results).let { done -> (1..sessions.size).filter { it !in done } }

    /** The sessions that come next: what the watch offers. */
    fun next(results: List<SwimResult>): List<Workout> = left(results).take(MonthPlan.WEEK).map { sessions[it - 1] }

    /** The date of every session that is left, one on each of the [days] from [today] on, or from tomorrow after a swim. */
    fun agenda(results: List<SwimResult>, days: Set<DayOfWeek>, today: LocalDate, zone: ZoneId): Map<Int, LocalDate> {
        if (days.isEmpty()) return emptyMap()
        val swims = results.map { it.startedAt } + marked.values
        val first = if (swims.any { it.toDate(zone) == today }) today.plusDays(1) else today
        return left(results).asSequence().zip(generateSequence(first) { it.plusDays(1) }.filter { it.dayOfWeek in days }).toMap()
    }

    /** Another level for the rest of the month; what was swum before stays done. */
    fun at(level: MonthPlan.Level, results: List<SwimResult>) =
        if (level == this.level) this else copy(level = level, marked = marked + swum(results).mapValues { it.value.startedAt })

    /** Up to 2.4 a month had 30 sessions. It goes on here after as many as were done of them. */
    fun shortened(results: List<SwimResult>): Month {
        val swum = results.filter { it.startedAt >= startedAt && it.name.contains(OF_THIRTY) }.map { it.name.substringBefore('/').toInt() }
        return copy(marked = (1..(marked.keys + swum).size.coerceAtMost(MonthPlan.SIZE)).associateWith { 0L })
    }

    fun toJson(): JSONObject = JSONObject().put("level", level.name).put("round", round)
        .put("start", startedAt).put("marked", JSONObject(marked.mapKeys { "${it.key}" }))

    companion object {
        fun fromJson(o: JSONObject) = Month(
            MonthPlan.Level.entries.firstOrNull { it.name == o.optString("level") } ?: MonthPlan.Level.MEDIUM,
            o.getInt("round").coerceAtLeast(0), o.getLong("start"),
            // Up to 2.4 only the numbers were kept.
            o.optJSONArray("marked")?.let { a -> (0 until a.length()).associate { a.getInt(it) to 0L } }
                ?: o.getJSONObject("marked").let { m -> m.keys().asSequence().associate { it.toInt() to m.getLong(it) } },
        )

        private val OF_THIRTY = Regex("""^\d{1,2}/30 """)
    }
}

fun Long.toDate(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

/** The next moment after [now] that is [minutes] after midnight on one of the [days]. */
fun nextReminder(days: Set<DayOfWeek>, minutes: Int, now: ZonedDateTime): ZonedDateTime? = (0L..7L)
    .map { now.toLocalDate().plusDays(it) }.filter { it.dayOfWeek in days }
    .map { it.atTime(minutes / 60, minutes % 60).atZone(now.zone) }.firstOrNull { it > now }
