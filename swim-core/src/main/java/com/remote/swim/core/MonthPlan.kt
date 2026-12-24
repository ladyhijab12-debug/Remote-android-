package com.remote.swim.core

import com.remote.swim.core.Zone.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * A month of 30 sessions between endurance and easy aerobic swimming. Every week has the same seven kinds of
 * session, so that it stays balanced, but no two sessions are alike. The distance grows for three weeks, the
 * fourth is light, and the month ends with the CSS test. A new round starts with other variants.
 */
object MonthPlan {
    const val SIZE = 30
    const val WEEK = 7
    private const val TEST_400 = "اختبار 400"
    private const val TEST_200 = "اختبار 200"
    private val NUMBER = Regex("""^(\d{1,2})/$SIZE """)

    enum class Level(val factor: Double) { LIGHT(0.6), MEDIUM(1.0), STRONG(1.35) }

    private class Kind(val name: String, val metres: Int, vararg val variants: Workout)

    private fun swim(focus: String, vararg sets: SwimSet) = Workout("", focus, sets.toList())
    private fun warm(distance: Int = 300) = SwimSet("إحماء ساهل", 1, distance, 30)
    private fun cool(distance: Int = 200) = SwimSet("تهدئة", 1, distance, 0)
    private fun build() = SwimSet("تصاعدي", 4, 50, 20)

    private val WEEKS = listOf(1.0, 1.08, 1.16, 0.7)

    private val KINDS = listOf(
        Kind("تقنية", 1800,
            swim("مد اليد مزيان قبل ما تسحب", warm(), SwimSet("Catch-up", 4, 50, 20), SwimSet("6 ركلات وبدّل", 4, 50, 20), SwimSet("حرة هادية", 8, 100, 20, ENDURANCE), cool()),
            swim("جر الما بالساعد كامل", warm(), SwimSet("Fist: قبضة", 4, 50, 20), SwimSet("Sculling", 4, 50, 20), SwimSet("حرة طويلة", 4, 200, 20, ENDURANCE), cool()),
            swim("تنفس بحال بحال فالجوج جناب", warm(), SwimSet("نفس كل 3 ضربات", 4, 50, 20), SwimSet("يد وحدة", 4, 50, 20), SwimSet("حرة: زلق كثر", 16, 50, 15, ENDURANCE), cool()),
            swim("نقص الضربات فكل طول", warm(), SwimSet("نقص الضربات", 4, 50, 20), SwimSet("زفير تحت الما", 4, 50, 20), SwimSet("حرة هادية", 6, 150, 20, ENDURANCE), cool()),
        ),
        Kind("تحمل", 2100,
            swim("نفس الوقت فكل تكرار", warm(), build(), SwimSet("تحمل ثابت", 14, 100, 15, ENDURANCE), cool()),
            swim("بدا بشوية وسالي أقوى", warm(), build(), SwimSet("تحمل تصاعدي", 7, 200, 20, ENDURANCE), cool()),
            swim("خلي النفس مرتاح من الأول حتى للآخر", warm(), SwimSet("رجلين بالطوافة", 4, 50, 20), SwimSet("تحمل طويل", 3, 400, 30, ENDURANCE), cool()),
            swim("ما ترفعش الراس ملي تعيا", warm(), SwimSet("Catch-up", 4, 50, 20), SwimSet("تحمل ثابت", 5, 300, 25, ENDURANCE), cool()),
        ),
        Kind("ظهر ورجلين", 1800,
            swim("الصبع الصغير كيدخل هو الأول", warm(), SwimSet("رجلين على الظهر", 6, 50, 15), SwimSet("ظهر عادي", 12, 50, 15, ENDURANCE), SwimSet("حرة هادية", 4, 100, 15), cool()),
            swim("دور الجسم من جنب لجنب", warm(), SwimSet("ظهر 6-3-6", 4, 50, 20), SwimSet("ظهر ثابت", 7, 100, 20, ENDURANCE), SwimSet("رجلين بالطوافة", 6, 50, 15), cool()),
            swim("خط واحد من الصباع حتى للرجلين", warm(), SwimSet("رجلين على الجنب", 6, 50, 15), SwimSet("ظهر ومن بعد حرة", 8, 100, 20, ENDURANCE), SwimSet("صدر ساهل", 4, 50, 20), cool()),
            swim("جر الما حتى للفخذ", warm(), SwimSet("رجلين على الظهر", 6, 50, 15), SwimSet("ظهر طويل", 5, 150, 20, ENDURANCE), SwimSet("ظهر: كاس", 4, 50, 20), cool()),
        ),
        Kind("عتبة", 2000,
            swim("آخر تكرار بوقت الأول", warm(), build(), SwimSet("وتيرة CSS", 9, 100, 15, THRESHOLD), SwimSet("هوائي ساهل", 4, 100, 15, ENDURANCE), cool()),
            swim("ما تزربش فالأول", warm(), build(), SwimSet("وتيرة CSS", 18, 50, 10, THRESHOLD), SwimSet("ظهر ساهل", 8, 50, 15), cool()),
            swim("شد نفس الضربة ملي تعيا", warm(), build(), SwimSet("وتيرة CSS", 4, 200, 20, THRESHOLD), SwimSet("هوائي ساهل", 2, 200, 20, ENDURANCE), cool()),
            swim("زفير كامل باش يرجع النفس", warm(), build(), SwimSet("وتيرة CSS", 6, 150, 20, THRESHOLD), SwimSet("صدر ومن بعد حرة", 4, 100, 15), cool()),
        ),
        Kind("هوائي طويل", 2300,
            swim("وتيرة تقدر تهضر فيها", warm(200), SwimSet("هوائي طويل", 5, 400, 30, ENDURANCE), cool(100)),
            swim("حافظ على نفس عدد الضربات", warm(200), SwimSet("هوائي مستمر", 10, 200, 15, ENDURANCE), cool(100)),
            swim("كتاف مرخيين", warm(200), SwimSet("هوائي", 20, 100, 10, ENDURANCE), cool(100)),
            swim("سالي مرتاح، ماشي مهلوك", warm(200), SwimSet("هوائي طويل", 7, 300, 25, ENDURANCE), cool(100)),
        ),
        Kind("هوائي وسرعة", 1900,
            swim("السرعة من طول الضربة ماشي من الزربة", warm(), SwimSet("سرعة", 6, 50, 45, SPRINT), SwimSet("هوائي ساهل", 9, 100, 15, ENDURANCE), SwimSet("رجلين بالطوافة", 4, 50, 15), cool()),
            swim("دفع مزيان من الحيط", warm(), SwimSet("قوي", 6, 50, 30, HARD), SwimSet("هوائي ساهل", 5, 200, 15, ENDURANCE), SwimSet("ظهر ساهل", 4, 50, 15), cool()),
            swim("الرجلين هما اللي كيزيدو السرعة", warm(), SwimSet("قوي", 4, 100, 45, HARD), SwimSet("هوائي ساهل", 18, 50, 10, ENDURANCE), SwimSet("رجلين على الجنب", 4, 50, 15), cool()),
            swim("كل واحدة أسرع من اللي قبل", warm(), SwimSet("كل مرة أسرع", 8, 50, 30, HARD), SwimSet("هوائي ساهل", 6, 150, 15, ENDURANCE), cool()),
        ),
        Kind("استشفاء", 1100,
            swim("بشوية بزاف، غير باش ترتاح", warm(200), SwimSet("زفير تحت الما", 4, 50, 20), SwimSet("حرة خفيفة", 6, 100, 20), cool(100)),
            swim("ما تحسبش الوقت اليوم", warm(200), SwimSet("ظهر ساهل", 12, 50, 20), SwimSet("رجلين بشوية", 4, 50, 20), cool(100)),
            swim("طول الجسم فالما", warm(200), SwimSet("صدر ساهل", 4, 50, 20), SwimSet("حرة طويلة وبشوية", 3, 200, 30), cool(100)),
            swim("كتاف مرخيين ونفس هادي", warm(200), SwimSet("Catch-up", 4, 50, 20), SwimSet("ظهر ومن بعد حرة", 6, 100, 20), cool(100)),
        ),
    )

    private val EASY_DAY = Kind("هوائي خفيف", 1200,
        swim("رتاح مزيان، غدا الاختبار", warm(), SwimSet("Catch-up", 4, 50, 20), SwimSet("هوائي ساهل", 6, 100, 20, ENDURANCE), cool(100)))

    private val TEST = swim("400 و200 بكل جهدك وبوقت ثابت: منهم كتخرج الوتيرة ديالك", warm(400), SwimSet("تصاعدي", 4, 50, 60),
        SwimSet(TEST_400, 1, 400, 600, HARD), SwimSet(TEST_200, 1, 200, 60, HARD), cool())

    /** [round] counts the months from 0. */
    fun sessions(level: Level, round: Int = 0): List<Workout> {
        val weeks = WEEKS.flatMapIndexed { week, growth ->
            // What rounding to whole repetitions takes from a session goes to the next one of the same week.
            var carry = 0.0
            KINDS.mapIndexed { k, kind ->
                val target = kind.metres * level.factor * growth + carry
                // Two directions, so that a new round also mixes the week in a new way.
                val variant = kind.variants[(week + round * (if (k % 2 == 0) 1 else 3)) % kind.variants.size]
                fit(kind, variant, level.factor, target).also { carry = target - it.metres }
            }
        }
        val easy = fit(EASY_DAY, EASY_DAY.variants[0], level.factor, EASY_DAY.metres * level.factor)
        return (weeks + easy + TEST.copy(name = "اختبار"))
            .mapIndexed { i, w -> w.copy(name = "${i + 1}/$SIZE ${w.name}") }
    }

    /** The number of the session, or null for a workout that is not from a month. */
    fun number(name: String): Int? = NUMBER.find(name)?.groupValues?.get(1)?.toInt()

    /** The name without the number: the same every week. */
    fun kind(name: String): String = name.replace(NUMBER, "")

    /** Threshold pace from the test session, null when [result] is another one or the times make no sense. */
    fun testPace(result: SwimResult): Int? {
        fun seconds(label: String) = result.reps.firstOrNull { it.label == label }?.let { (it.timeMs / 1000).toInt() }
        return cssPace(seconds(TEST_400) ?: return null, seconds(TEST_200) ?: return null)
    }

    /** The level changes every set; the main one then fills up to [metres]. */
    private fun fit(kind: Kind, base: Workout, level: Double, metres: Double): Workout {
        val sets = base.sets.map { s ->
            if (s.reps > 1) s.copy(reps = maxOf(2, (s.reps * level).roundToInt()))
            else s.copy(distance = maxOf(100, (s.distance * level / 100).roundToInt() * 100))
        }
        val main = sets.indices.maxByOrNull { sets[it].reps * sets[it].distance }!!
        val others = sets.sumOf { it.reps * it.distance } - sets[main].reps * sets[main].distance
        val reps = ((metres - others) / sets[main].distance).roundToInt().coerceAtLeast(2)
        return base.copy(name = kind.name, sets = sets.mapIndexed { i, s -> if (i == main) s.copy(reps = reps) else s })
    }
}

/** A month that is running since [startedAt]. [marked] are the sessions that the user ticked off by hand. */
data class Month(val level: MonthPlan.Level, val round: Int, val startedAt: Long, val marked: Set<Int> = emptySet()) {
    val sessions: List<Workout> = MonthPlan.sessions(level, round)

    /** The sessions that the watch recorded, at least for the larger part, by number. */
    fun swum(results: List<SwimResult>): Map<Int, SwimResult> = results.filter { r ->
        val session = MonthPlan.number(r.name)?.let { sessions.getOrNull(it - 1) }
        r.startedAt >= startedAt && session != null && r.distance * 2 >= session.metres
    }.sortedBy { it.startedAt }.associateBy { MonthPlan.number(it.name)!! }

    fun done(results: List<SwimResult>): Set<Int> = marked + swum(results).keys

    /** The sessions that come next: what the watch offers. */
    fun next(results: List<SwimResult>): List<Workout> {
        val done = done(results)
        return sessions.filterIndexed { i, _ -> i + 1 !in done }.take(MonthPlan.WEEK)
    }

    /** Another level for the rest of the month; what was swum before stays done. */
    fun at(level: MonthPlan.Level, results: List<SwimResult>) =
        if (level == this.level) this else copy(level = level, marked = done(results))

    fun toJson(): JSONObject = JSONObject().put("level", level.name).put("round", round)
        .put("start", startedAt).put("marked", JSONArray(marked.toList()))

    companion object {
        fun fromJson(o: JSONObject) = Month(
            MonthPlan.Level.entries.firstOrNull { it.name == o.optString("level") } ?: MonthPlan.Level.MEDIUM,
            o.getInt("round").coerceAtLeast(0), o.getLong("start"),
            o.getJSONArray("marked").let { a -> (0 until a.length()).map(a::getInt).toSet() },
        )
    }
}
