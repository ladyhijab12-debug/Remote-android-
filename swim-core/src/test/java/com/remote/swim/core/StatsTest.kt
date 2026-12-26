package com.remote.swim.core

import org.junit.Assert.*
import org.junit.Test

class StatsTest {
    private val day = 24 * 3600_000L
    private val now = 1_800_000_000_000L

    private fun swim(weeksAgo: Int, distance: Int = 100, name: String = "a", strokes: Int = 40) = SwimResult(
        now - weeksAgo * 7 * day, name, 25, 600_000, 0, 0, listOf(RepResult("x", distance, distance / 25, distance * 1200L, strokes, 0)),
    )

    @Test fun theRunningWeekDoesNotBreakTheStreak() {
        assertEquals(0, Stats.streak(emptyList(), now))
        assertEquals(3, Stats.streak(listOf(swim(1), swim(2), swim(3), swim(5)), now))
        assertEquals(2, Stats.streak(listOf(swim(0), swim(1), swim(3)), now))
        assertEquals(0, Stats.streak(listOf(swim(2)), now))
    }

    @Test fun badgesKeepTheBestStreak() {
        val badges = Stats.badges(listOf(swim(9, 1500), swim(8), swim(7), swim(6), swim(0)), now).associateBy { it.name }
        assertTrue(badges.getValue("أول حصة").earned)
        assertTrue(badges.getValue("4 أسابيع متتابعة").earned)
        assertTrue(badges.getValue("1000 م فحصة وحدة").earned)
        assertFalse(badges.getValue("2000 م فحصة وحدة").earned)
        assertEquals(5, badges.getValue("10 حصص").done)
        assertTrue(Stats.badges(emptyList(), now).none { it.earned })
    }

    @Test fun swimsAddUp() {
        assertEquals(Total(), Stats.total(emptyList()))
        assertEquals(Total(metres = 1600, swims = 2, minutes = 20), Stats.total(listOf(swim(1, 1500), swim(0))))
        assertEquals(Total(metres = 41_600, swims = 32, minutes = 1520), Total(40_000, 30, 1500) + Stats.total(listOf(swim(1, 1500), swim(0))))
    }

    @Test fun badgesForTheTotalFollowTheTotal() {
        val badges = Stats.badges(listOf(swim(0, 1500)), now, Total(metres = 49_999, swims = 10, minutes = 900)).associateBy { it.name }
        assertTrue(badges.getValue("10 حصص").earned)
        assertTrue(badges.getValue("10 كلم فالمجموع").earned)
        assertEquals(49, badges.getValue("50 كلم فالمجموع").done)
        assertFalse("nobody knows how long the others were", badges.getValue("2000 م فحصة وحدة").earned)
        assertTrue("swum before, but not with this app", Stats.badges(emptyList(), now, Total(swims = 1)).first { it.name == "أول حصة" }.earned)
    }

    @Test fun comparesWithTheSameWorkoutOnly() {
        val today = swim(0, name = "a")
        assertEquals(2, ((now - Stats.previous(listOf(today, swim(1, name = "b"), swim(2), swim(3)), today)!!.startedAt) / (7 * day)).toInt())
        assertNull(Stats.previous(listOf(today), today))
    }

    @Test fun sessionsOfAMonthCompareByKind() {
        val today = swim(0, name = "12/30 تحمل")
        val before = swim(1, name = "5/30 تحمل")
        assertEquals(before, Stats.previous(listOf(today, before, swim(0, name = "6/30 تحمل").copy(pool = 50)), today))
    }

    @Test fun onlySessionsThatCompareAreInTheTrend() {
        val slip = swim(1, 400).let { it.copy(reps = it.reps + RepResult("x", 25, 1, 900, 0, 0)) }
        val all = listOf(swim(0, 400), slip, swim(2, 100), swim(3, 400).copy(pool = 50), swim(4, 400), swim(5, 400))
        assertEquals(listOf(5, 4, 0), Stats.comparable(all, 9).map { ((now - it.startedAt) / (7 * day)).toInt() })
        assertEquals(2, Stats.comparable(all, 2).size)
        assertEquals(emptyList<SwimResult>(), Stats.comparable(listOf(swim(2, 100)), 9))
    }

    @Test fun ticksEncloseTheValues() {
        assertEquals(listOf(100, 110, 120), Stats.ticks(listOf(118, 104, 109)))
        assertEquals(listOf(40, 41), Stats.ticks(listOf(40, 40)))
        for (low in 0..200 step 7) for (range in 0..900 step 13) {
            val ticks = Stats.ticks(listOf(low + range, low))
            assertTrue("$low $range $ticks", ticks.size in 2..4 && ticks.first() <= low && ticks.last() >= low + range)
        }
    }

    @Test fun swolfOfASessionLeavesOutUnknownStrokes() {
        val known = RepResult("x", 100, 4, 120_000, 40, 0)
        val result = swim(0).copy(reps = listOf(known, known.copy(strokes = 0, timeMs = 500_000)))
        assertEquals(40, result.swolf)
        assertNull(result.copy(reps = listOf(known.copy(strokes = 0))).swolf)
    }

    @Test fun aDrillGoesAfterTheWarmUp() {
        val drill = Drills.GROUPS.first().second.first()
        val workout = Programs.BEGINNER[0]
        assertEquals(drill.set, workout.with(drill).sets[1])
        assertEquals(workout.sets.size + 1, workout.with(drill).sets.size)
    }
}
