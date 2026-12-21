package com.remote.swim.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SwimEngineTest {
    private fun engine(vararg sets: SwimSet, pool: Int = 25, css: Int = 0) =
        SwimEngine(Workout("t", "", sets.toList()), pool, css, 1L, 0)

    @Test fun lengthsCompleteARepThenRestThenNextRep() {
        val e = engine(SwimSet("free", 2, 50, 20))
        e.onLengths(1, 25_000)
        assertEquals(1, e.lengths)
        e.onLengths(1, 50_000)
        assertTrue(e.step is Step.Rest)
        assertEquals(15_000, e.restLeft(55_000))
        e.tick(67_500)
        e.tick(70_100)
        assertEquals(2, (e.step as Step.Swim).rep)
        assertEquals(100, e.stepElapsed(70_100))
        assertEquals(listOf(Cue.SWIM, Cue.REST, Cue.GET_READY, Cue.SWIM), e.drainCues())
        e.onLengths(2, 120_000)
        assertTrue(e.isFinished)
        val r = e.result(500_000)
        assertEquals(100, r.distance)
        assertEquals(120_000, r.durationMs)
        assertEquals(100_000, r.swimMs)
        assertEquals(100_000, r.paceMsPer100)
    }

    @Test fun buttonCountsTheMissedLengthAndTheLateOneIsIgnored() {
        val e = engine(SwimSet("free", 2, 50, 5))
        e.onLengths(1, 25_000)
        e.press(50_000)                    // sensor missed the finish
        e.onLengths(1, 51_000)             // late report during the rest
        assertEquals(50, e.distance)
        e.press(52_000)                    // skip the rest
        e.onLengths(1, 54_000)             // still the old length
        assertEquals(0, e.lengths)
        e.onLengths(1, 77_000)
        assertEquals(1, e.lengths)
        assertEquals(75, e.distance)
    }

    @Test fun lateBatchLandsInTheRightStep() {
        val e = engine(SwimSet("free", 2, 25, 10))
        e.onLengths(1, 25_000)
        // No tick happened: the rest ended at 35 s and this length was swum afterwards.
        e.onLengths(1, 60_000)
        assertTrue(e.isFinished)
        assertEquals(listOf(25_000L, 25_000L), e.result(0).reps.map { it.timeMs })
    }

    @Test fun pauseStopsTheClockAndIgnoresLengths() {
        val e = engine(SwimSet("free", 1, 50, 0))
        e.pause(10_000)
        e.onLengths(1, 30_000)
        assertEquals(0, e.lengths)
        assertEquals(10_000, e.totalElapsed(40_000))
        e.press(40_000)
        assertFalse(e.isFinished)
        e.resume(60_000)
        assertEquals(15_000, e.stepElapsed(65_000))
    }

    @Test fun finishKeepsThePartialRep() {
        val e = engine(SwimSet("free", 4, 100, 20))
        e.onLengths(3, 80_000)
        e.finish(90_000)
        assertEquals(75, e.result(0).distance)
        assertEquals(90_000, e.result(0).durationMs)
    }

    @Test fun finishWhilePausedUsesThePauseTime() {
        val e = engine(SwimSet("free", 1, 100, 0))
        e.onLengths(1, 25_000)
        e.pause(30_000)
        e.finish(90_000)
        assertEquals(30_000, e.result(0).durationMs)
        assertEquals(30_000, e.result(0).reps.single().timeMs)
    }

    @Test fun undoReturnsToTheRep() {
        val e = engine(SwimSet("free", 2, 50, 20))
        e.onLengths(2, 40_000)
        assertTrue(e.canUndo)
        e.undo()
        assertEquals(1, e.lengths)
        assertEquals(45_000, e.stepElapsed(45_000))
        e.onLengths(1, 50_000)
        assertEquals(listOf(50_000L), e.result(0).reps.map { it.timeMs })
    }

    @Test fun freeSwimAlternatesUntilFinished() {
        val e = SwimEngine(Workout.FREE, 25, 100, 1L, 0)
        e.onLengths(10, 250_000)
        assertEquals(250, e.distance)
        e.press(255_000)
        assertTrue(e.step is Step.Rest)
        e.tick(900_000)
        assertTrue(e.step is Step.Rest)
        e.press(300_000)
        e.onLengths(2, 350_000)
        e.finish(351_000)
        assertEquals(listOf(250, 50), e.result(0).reps.map { it.distance })
    }

    @Test fun strokesHeartRateAndSwolf() {
        val e = engine(SwimSet("free", 1, 50, 20), SwimSet("back", 1, 50, 0))
        e.onStrokes(10, 20_000)
        e.onLengths(2, 50_000)
        e.onStrokes(10, 49_000)             // reported after the rep ended
        e.onStrokes(5, 55_000)              // waving during the rest
        listOf(120, 0, 140).forEach(e::onHeartRate)
        val r = e.result(60_000)
        assertEquals(20, r.reps.single().strokes)
        assertEquals(35, r.reps.single().swolf)
        assertEquals(130, r.avgHr)
        assertEquals(140, r.maxHr)
    }

    @Test fun targetsFollowCssAndPoolLength() {
        val e = engine(SwimSet("t", 1, 50, 0, Zone.THRESHOLD), css = 105)
        assertEquals(52_500, (e.step as Step.Swim).targetMs)
        val odd = engine(SwimSet("t", 1, 50, 0, Zone.ENDURANCE), pool = 33, css = 105)
        assertEquals(2, (odd.step as Step.Swim).targetLengths)
        assertEquals(75_900, (odd.step as Step.Swim).targetMs)  // 66 m at 1:55
        assertEquals(0, (engine(SwimSet("t", 1, 50, 0, Zone.HARD)).step as Step.Swim).targetMs)
    }

    @Test fun cssAndTimes() {
        assertEquals(105, cssPace(400, 190))
        assertNull(cssPace(300, 200))
        assertEquals(400, parseTime("6:40"))
        assertEquals(90, parseTime("90"))
        assertNull(parseTime("6:75"))
        assertNull(parseTime("abc"))
        assertEquals("1:05", formatTime(65_900))
        assertEquals("1:01:01", formatTime(3_661_000))
    }

    @Test fun builtInProgramsHaveTheIntendedVolume() {
        fun totals(p: List<Workout>, pool: Int) = p.map { it.totalDistance(pool) }
        for (pool in listOf(25, 50)) {
            assertEquals(listOf(1000, 1200, 1000), totals(Programs.BEGINNER, pool))
            assertEquals(listOf(2200, 2600, 2300), totals(Programs.INTERMEDIATE, pool))
            assertEquals(listOf(3600, 3600, 3800), totals(Programs.ADVANCED, pool))
        }
    }

    @Test fun jsonRoundTrip() {
        val plan = SwimPlan(50, 105, Programs.ADVANCED)
        assertEquals(plan, SwimPlan.fromJson(JSONObject(plan.toJson().toString())))
        val e = engine(SwimSet("free", 1, 50, 0, Zone.THRESHOLD), css = 100)
        e.onLengths(2, 50_000)
        val r = e.result(0)
        assertEquals(r, SwimResult.fromJson(JSONObject(r.toJson().toString())))
    }
}
