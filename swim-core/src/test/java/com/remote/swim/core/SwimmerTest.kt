package com.remote.swim.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SwimmerTest {
    private val step = 1 / 60.0
    private fun frames(move: Move, seconds: Int = 40) = (0 until (seconds / step).toInt()).map { Swimmer.frame(move, it * step) }

    @Test fun theBodyKeepsItsSize() {
        val arm = listOf(0.30, 0.26, 0.18)
        val leg = listOf(0.42, 0.40, 0.20)
        for (move in Move.entries) for (f in frames(move, 20)) {
            f.body.arms.forEach { a -> arm.forEachIndexed { i, size -> assertEquals("$move", size, (a[i + 1] - a[i]).length, 1e-6) } }
            f.body.legs.forEach { l -> leg.forEachIndexed { i, size -> assertEquals("$move", size, (l[i + 1] - l[i]).length, 1e-6) } }
        }
    }

    @Test fun nothingJumps() {
        for (move in Move.entries) frames(move).zipWithNext { a, b ->
            assertTrue("$move only goes ahead", b.way >= a.way)
            if (a.part == b.part) {
                val joints = { f: Frame -> (f.body.arms + f.body.legs).flatten() + f.body.head }
                val fastest = joints(a).zip(joints(b)) { p, q -> (q - p).length }.max() / step
                assertTrue("$move at ${a.way}: $fastest m/s", fastest < 9)
                assertTrue("$move: the head turns too fast", (b.body.face - a.body.face).length / step < 16)
            }
        }
    }

    /** An arm goes back under the water and comes to the front over it. */
    @Test fun theArmsPullUnderWaterAndComeBackOverIt() {
        for (move in listOf(Move.FREE, Move.FAST, Move.CATCH_UP, Move.FIST, Move.PULL, Move.SWITCH, Move.BACK, Move.BACK_636, Move.FLY)) {
            for (side in 0..1) {
                val hand = frames(move).map { it.body.arms[side].last() }
                hand.zipWithNext { a, b ->
                    val speed = (b.x - a.x) / step
                    if (a.y > 0.08) assertTrue("$move: over the water it goes ahead", speed > -0.3)
                    if (a.y < -0.35) assertTrue("$move: deep down it goes back", speed < 0.3)
                }
                assertTrue("$move is seen over the water", hand.maxOf { it.y } > 0.09)
                assertTrue("$move pulls deep", hand.minOf { it.y } < -0.4)
            }
        }
    }

    @Test fun catchUpWaitsForTheOtherHand() {
        val f = frames(Move.CATCH_UP)
        val near = f.minOf { (it.body.arms[0].last() - it.body.arms[1].last()).length }
        assertTrue("the hands meet: $near", near < 0.12)
        assertTrue("always one hand in front", f.all { b -> b.body.arms.any { it.last().x > 0.55 } })
        assertTrue("other crawl does not wait", frames(Move.FAST).any { b -> b.body.arms.none { it.last().x > 0.55 } })
    }

    @Test fun oneArmSwimsAndTheOtherRests() {
        val f = frames(Move.ONE_ARM)
        assertTrue(f.all { it.body.arms[1].last().x > 0.55 })
        assertTrue(f.any { it.body.arms[0].last().x < -0.4 })
    }

    @Test fun sixKicksThenTheSwitch() {
        for (move in listOf(Move.SWITCH, Move.BACK_636)) {
            val f = frames(move)
            val counts = f.map { it.count }.fold(listOf<Int>()) { all, c -> if (all.lastOrNull() == c) all else all + c }.filter { it > 0 }
            val strokes = if (move == Move.SWITCH) listOf() else listOf(1, 2, 3)
            assertEquals("$move", (1..6) + strokes + (1..6), counts.take(12 + strokes.size))
            fun side(b: Body) = b.arms[0][0].y - b.arms[1][0].y
            val sides = f.filter { it.count == 4 }.map { side(it.body) > 0 }
            assertTrue("$move: on both sides", true in sides && false in sides)
            assertTrue("$move: well on the side", f.filter { it.count == 4 }.all { abs(side(it.body)) > 0.25 })
        }
    }

    @Test fun breathingEveryThreeStrokesChangesTheSide() {
        val breaths = frames(Move.BREATHE_3).map { f -> f.body.face.z.let { if (it > 0.8) 1 else if (it < -0.8) -1 else 0 } }
            .fold(listOf<Int>()) { all, s -> if (all.lastOrNull() == s) all else all + s }.filter { it != 0 }
        assertTrue("$breaths", breaths.size > 5)
        breaths.zipWithNext { a, b -> assertEquals(-a, b) }
        assertTrue(frames(Move.BREATHE_3).filter { abs(it.body.face.z) > 0.8 }.all { it.count == 3 })
    }

    @Test fun onTheBackTheHeadIsStillAndTheKneesStayDown() {
        for (move in listOf(Move.BACK, Move.BACK_KICK, Move.BACK_CUP, Move.BACK_FINGER, Move.BACK_636)) {
            val f = frames(move)
            assertEquals("$move", 1, f.map { it.body.head to it.body.face }.toSet().size)
            assertTrue("$move looks up", f[0].body.face.y > 0.9)
            assertTrue("$move", f.all { b -> b.body.legs.all { it[1].y < 0 } })
        }
    }

    @Test fun theFaceIsDownUnlessTheSwimmerBreathes() {
        for (move in listOf(Move.FREE, Move.STEADY, Move.EXHALE, Move.PULL)) {
            val f = frames(move)
            val out = f.count { it.body.face.z > 0.5 } / f.size.toDouble()
            assertTrue("$move: a short breath, a long time in the water: $out", out in 0.12..0.35)
        }
    }

    @Test fun breaststrokeAndButterflyAreSymmetric() {
        for (move in listOf(Move.BREAST, Move.FLY)) for (f in frames(move)) for (limbs in listOf(f.body.arms, f.body.legs))
            limbs[0].zip(limbs[1]) { a, b -> assertEquals("$move", 0.0, (a - Vec(b.x, b.y, -b.z)).length, 1e-6) }
        val hands = frames(Move.BREAST).map { it.body.arms[0].last().y }
        assertTrue("the hands stay in the water", hands.max() < 0.03)
    }

    @Test fun mixedExercisesShowEveryPart() {
        fun cues(move: Move) = frames(move).map { it.cue }.distinct()
        assertEquals(listOf("فراشة", "ظهر", "صدر", "حرة"), cues(Move.MEDLEY))
        assertEquals(listOf("ظهر", "حرة"), cues(Move.BACK_FREE))
        assertEquals(listOf("صدر", "حرة"), cues(Move.BREAST_FREE))
        assertEquals(listOf("ظهر", "صدر"), cues(Move.BACK_BREAST))
    }

    @Test fun fasterExercisesAreFaster() {
        fun speed(move: Move, from: Int = 0, to: Int = 40) = frames(move, to).let { f -> (f.last().way - f[(from / step).toInt()].way) / (to - from) }
        assertTrue(speed(Move.COOL_DOWN) < speed(Move.STEADY))
        assertTrue(speed(Move.STEADY) < speed(Move.PACE))
        assertTrue(speed(Move.PACE) < speed(Move.FAST))
        assertTrue(speed(Move.BUILD, 0, 2) < speed(Move.BUILD, 9, 11))
    }
}
