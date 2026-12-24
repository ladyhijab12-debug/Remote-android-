package com.remote.swim.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class MonthPlanTest {
    @Test fun fourDifferentSessionsAWeek() {
        assertEquals(4, MonthPlan.WEEK)
        for (level in MonthPlan.Level.entries) for (round in 0..8) {
            val month = MonthPlan.sessions(level, round)
            assertEquals(16, month.size)
            assertEquals("$level $round: no session twice", 16, month.map { it.sets }.toSet().size)
            month.forEachIndexed { i, w -> assertEquals(i + 1, MonthPlan.number(w.name)) }
            for (w in month) {
                assertTrue(w.name, w.sets.all { it.distance % 50 == 0 && it.reps in 1..40 })
                assertTrue(w.name, w.sets.first().label.startsWith("إحماء") && w.sets.last().label == "تهدئة")
            }
            val next = MonthPlan.sessions(level, round + 1)
            for (i in 0 until 15) assertNotEquals("$level $round: the next month is new", month[i].sets, next[i].sets)
        }
    }

    @Test fun everyWeekHasTechniqueEnduranceSpeedAndDistance() {
        val weeks = MonthPlan.sessions(MonthPlan.Level.MEDIUM).map { MonthPlan.kind(it.name) }.chunked(4)
        assertEquals(listOf("تقنية", "تحمل", "عتبة", "هوائي طويل"), weeks[0])
        assertEquals(listOf("ظهر ورجلين", "تحمل", "هوائي وسرعة", "هوائي طويل"), weeks[1])
        assertEquals(weeks[0], weeks[2])
        assertEquals(listOf("ظهر ورجلين", "تحمل", "هوائي وسرعة", "اختبار"), weeks[3])
    }

    @Test fun aSessionFitsTheLevel() {
        val metres = mapOf(MonthPlan.Level.LIGHT to 1100..1900, MonthPlan.Level.MEDIUM to 1900..3100, MonthPlan.Level.STRONG to 2600..4200)
        for ((level, range) in metres) for (w in MonthPlan.sessions(level).take(12)) assertTrue("${w.name} ${w.metres}", w.metres in range)
    }

    @Test fun namesOfOldMonthsKeepTheirKind() {
        assertEquals("تحمل", MonthPlan.kind("12/30 تحمل"))
        assertEquals("تحمل", MonthPlan.kind("2/16 تحمل"))
        assertNull("not from this month", MonthPlan.number("12/30 تحمل"))
        assertEquals("a name of the user stays", "3/4 كاس", MonthPlan.kind("3/4 كاس"))
    }

    @Test fun growsThreeWeeksAndThenRests() {
        val report = StringBuilder()
        for (level in MonthPlan.Level.entries) for (round in 0..3) {
            val weeks = MonthPlan.sessions(level, round).chunked(MonthPlan.WEEK).map { week -> week.sumOf { it.metres } }
            report.append("$level $round $weeks\n")
            for (i in 1..2) assertTrue("$level $weeks", weeks[i] > weeks[i - 1] && weeks[i] <= weeks[i - 1] * 1.12)
            assertTrue("$level $weeks", weeks[3] < weeks[2] * 0.75)
        }
        // Every session of the first month, to be read by a person.
        File("build/month.txt").writeText(report.toString() + MonthPlan.Level.entries.flatMap { MonthPlan.sessions(it) }.joinToString("\n") { w ->
            "${w.name} · ${w.metres} m · ${w.estimateSec(135) / 60} min | ${w.focus} | " + w.sets.joinToString(" + ") { "${it.reps}x${it.distance} ${it.label} r${it.restSec}" }
        })
    }

    @Test fun mostOfItIsAerobic() {
        for (level in MonthPlan.Level.entries) {
            val sets = MonthPlan.sessions(level).flatMap { it.sets }
            val total = sets.sumOf { it.reps * it.distance }.toDouble()
            fun share(vararg zones: Zone) = sets.filter { it.zone in zones }.sumOf { it.reps * it.distance } / total
            assertTrue("$level", share(Zone.EASY, Zone.ENDURANCE) in 0.80..0.95)
            assertTrue("$level", share(Zone.HARD, Zone.SPRINT) in 0.02..0.10)
        }
    }

    private fun swum(month: Month, n: Int, distance: Int, at: Long = 10) =
        SwimResult(at, month.sessions[n - 1].name, 25, 1, 0, 0, listOf(RepResult("", distance, 1, 1, 0, 0)))

    @Test fun theNextSessionsFollowWhatWasSwum() {
        val month = Month(MonthPlan.Level.LIGHT, 0, 10, mapOf(2 to 10L))
        assertEquals(listOf(1, 3, 4, 5), month.next(emptyList()).map { MonthPlan.number(it.name) })
        val results = listOf(swum(month, 3, 900), swum(month, 4, 100), swum(month, 5, 900, at = 9), swum(month, 6, 900).copy(name = "x"))
        assertEquals("too short, too old and other swims do not count", setOf(2, 3), month.done(results))
        assertEquals(listOf(1, 4, 5, 6), month.next(results).map { MonthPlan.number(it.name) })
        assertEquals(emptyList<Workout>(), month.copy(marked = (1..16).associateWith { 10L }).next(results))
    }

    @Test fun anotherLevelKeepsTheProgress() {
        val light = Month(MonthPlan.Level.LIGHT, 0, 10)
        val results = listOf(swum(light, 1, 800))
        val strong = light.at(MonthPlan.Level.STRONG, results)
        assertEquals(setOf(1), strong.done(results))
        assertTrue(strong.sessions[1].metres > 2 * light.sessions[1].metres)
        assertEquals("with the day of the swim", mapOf(1 to 10L), strong.marked)
        assertEquals(strong, Month.fromJson(JSONObject(strong.toJson().toString())))
    }

    @Test fun aMonthOfThirtySessionsGoesOnAfterAsManyAsWereDone() {
        val old = Month.fromJson(JSONObject("""{"level":"STRONG","round":2,"start":10,"marked":[1,3]}"""))
        fun old(n: Int, at: Long) = SwimResult(at, "$n/30 تحمل", 25, 1, 0, 0, emptyList())
        val month = old.shortened(listOf(old(2, 11), old(3, 12), old(4, 9), old(2, 13)))
        assertEquals(MonthPlan.Level.STRONG to 2, month.level to month.round)
        assertEquals("1, 2 and 3 of the old ones", setOf(1, 2, 3), month.done(emptyList()))
        assertEquals("never more than there are", 16, old.copy(marked = (1..29).associateWith { 0L }).shortened(emptyList()).done(emptyList()).size)
    }

    private val zone = ZoneId.of("Africa/Casablanca")
    private fun at(day: Int, hour: Int) = LocalDate.of(2027, 1, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun everySessionHasItsDay() {
        // The first of January 2027 is a Friday.
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)
        val month = Month(MonthPlan.Level.LIGHT, 0, at(1, 8))
        fun agenda(month: Month, results: List<SwimResult>, today: Int) =
            month.agenda(results, days, LocalDate.of(2027, 1, today), zone).mapValues { it.value.dayOfMonth }
        val all = agenda(month, emptyList(), 1)
        assertEquals((1..16).toList(), all.keys.toList())
        assertEquals(listOf(2, 4, 5, 7, 9, 11, 12, 14, 16, 18, 19, 21, 23, 25, 26, 28), all.values.toList())

        assertEquals("today when it is a swim day", 4, agenda(month, emptyList(), 4)[1])
        val first = listOf(swum(month, 1, 900, at = at(4, 23)))
        assertEquals("not twice on one day", mapOf(2 to 5, 3 to 7), agenda(month, first, 4).filterKeys { it <= 3 })
        assertEquals("ticked off by hand counts as well", 5, agenda(month.copy(marked = mapOf(1 to at(4, 9))), emptyList(), 4)[2])
        assertEquals("another swim too", 5, agenda(month, listOf(first[0].copy(name = "x")), 4)[1])
        assertEquals("a missed day moves the rest", 7, agenda(month, first, 7)[2])
        assertEquals(emptyMap<Int, LocalDate>(), month.agenda(emptyList(), emptySet(), LocalDate.of(2027, 1, 1), zone))
    }

    @Test fun theReminderComesOnTheNextSwimDay() {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
        fun next(day: Int, hour: Int, minutes: Int = 18 * 60) =
            nextReminder(days, minutes, LocalDate.of(2027, 1, day).atTime(hour, 0).atZone(zone))?.toLocalDateTime()?.toString()
        assertEquals("2027-01-01T18:00", next(1, 17))
        assertEquals("not now again", "2027-01-04T18:00", next(1, 18))
        assertEquals("2027-01-04T06:30", next(2, 12, 6 * 60 + 30))
        assertEquals("only one day a week", "2027-01-08T07:00", nextReminder(setOf(DayOfWeek.FRIDAY), 420, LocalDate.of(2027, 1, 1).atTime(7, 0).atZone(zone))?.toLocalDateTime().toString())
        assertNull(nextReminder(emptySet(), 600, LocalDate.of(2027, 1, 1).atStartOfDay(zone)))
    }

    @Test fun theTestGivesThePace() {
        val test = MonthPlan.sessions(MonthPlan.Level.MEDIUM).last()
        val times = mapOf(400 to 480_900L, 200 to 225_100L)
        val result = SwimResult(1, test.name, 25, 1, 0, 0, test.sets.flatMap { s ->
            List(s.reps) { RepResult(s.label, s.distance, 1, if (s.label.startsWith("اختبار")) times.getValue(s.distance) else 60_000, 0, 0) }
        })
        assertEquals(128, MonthPlan.testPace(result))
        assertNull(MonthPlan.testPace(result.copy(reps = result.reps.dropLast(2))))
    }
}
