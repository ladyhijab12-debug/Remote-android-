package com.remote.swim.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MonthPlanTest {
    @Test fun thirtyDifferentSessions() {
        for (level in MonthPlan.Level.entries) for (round in 0..4) {
            val month = MonthPlan.sessions(level, round)
            assertEquals(30, month.size)
            assertEquals("$level $round: no session twice", 30, month.map { it.sets }.toSet().size)
            month.forEachIndexed { i, w -> assertEquals(i + 1, MonthPlan.number(w.name)) }
            for (w in month) {
                assertTrue(w.name, w.sets.all { it.distance % 50 == 0 && it.reps in 1..40 })
                assertTrue(w.name, w.sets.first().label.startsWith("إحماء") && w.sets.last().label == "تهدئة")
            }
        }
        assertNotEquals("the next month is new", MonthPlan.sessions(MonthPlan.Level.MEDIUM, 0)[0].sets, MonthPlan.sessions(MonthPlan.Level.MEDIUM, 1)[0].sets)
    }

    @Test fun growsThreeWeeksAndThenRests() {
        val report = StringBuilder()
        for (level in MonthPlan.Level.entries) for (round in 0..3) {
            val weeks = MonthPlan.sessions(level, round).take(28).chunked(7).map { week -> week.sumOf { it.metres } }
            report.append("$level $round $weeks\n")
            for (i in 1..2) assertTrue("$level $weeks", weeks[i] > weeks[i - 1] && weeks[i] <= weeks[i - 1] * 1.10)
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
            assertTrue("$level", share(Zone.EASY, Zone.ENDURANCE) in 0.78..0.92)
            assertTrue("$level", share(Zone.HARD, Zone.SPRINT) in 0.02..0.10)
        }
    }

    private fun swum(month: Month, n: Int, distance: Int, at: Long = 10) =
        SwimResult(at, month.sessions[n - 1].name, 25, 1, 0, 0, listOf(RepResult("", distance, 1, 1, 0, 0)))

    @Test fun theNextSessionsFollowWhatWasSwum() {
        val month = Month(MonthPlan.Level.LIGHT, 0, 10, setOf(2))
        assertEquals(listOf(1, 3, 4, 5, 6, 7, 8), month.next(emptyList()).map { MonthPlan.number(it.name) })
        val results = listOf(swum(month, 3, 900), swum(month, 4, 100), swum(month, 5, 900, at = 9), swum(month, 6, 900).copy(name = "x"))
        assertEquals("too short, too old and other swims do not count", setOf(2, 3), month.done(results))
        assertEquals(listOf(1, 4, 5, 6, 7, 8, 9), month.next(results).map { MonthPlan.number(it.name) })
        assertEquals(emptyList<Workout>(), month.copy(marked = (1..30).toSet()).next(results))
    }

    @Test fun anotherLevelKeepsTheProgress() {
        val light = Month(MonthPlan.Level.LIGHT, 0, 10)
        val results = listOf(swum(light, 1, 800))
        val strong = light.at(MonthPlan.Level.STRONG, results)
        assertEquals(setOf(1), strong.done(results))
        assertTrue(strong.sessions[1].metres > 2 * light.sessions[1].metres)
        assertEquals(strong, Month.fromJson(org.json.JSONObject(strong.toJson().toString())))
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
