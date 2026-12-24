package com.remote.swim.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A point or a direction in metres: [x] ahead, [y] up from the surface, [z] towards the viewer. */
data class Vec(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec(x * k, y * k, z * k)
    val length get() = sqrt(x * x + y * y + z * z)
    fun unit() = this * (1 / length)
}

/**
 * The body at one moment. An arm is shoulder, elbow, wrist and finger tips, a leg is hip, knee, ankle and toes;
 * the side of the viewer comes first. [face] is where the face looks.
 */
class Body(val arms: List<List<Vec>>, val legs: List<List<Vec>>, val head: Vec, val face: Vec)

/**
 * One moment of an exercise: [way] metres are swum, [count] is the kick, stroke or step to count, [cue] a word for
 * this moment, [marks] where to look, and [effort] goes from 0 to 1. The picture may cut where [part] changes.
 */
class Frame(
    val body: Body,
    val way: Double,
    val part: Int = 0,
    val count: Int = 0,
    val cue: String = "",
    val marks: List<Vec> = emptyList(),
    val effort: Double = 0.0,
)

/** Shows how to swim each [Move]: where the whole body is at any second. */
object Swimmer {
    fun frame(move: Move, t: Double): Frame = when (move) {
        Move.WARM_UP -> crawl(t / 1.3, t * 0.9)
        Move.COOL_DOWN -> crawl(t / 1.4, t * 0.8)
        Move.FREE -> crawl(t / 1.15, t)
        Move.STEADY -> crawl(t / 1.05, t * 1.1)
        Move.PACE -> crawl(t / 0.9, t * 1.3)
        Move.TEST -> crawl(t / 0.78, t * 1.45, wait = 0.38)
        Move.FAST -> crawl(t / 0.62, t * 1.8, wait = 0.44, breath = 4)
        Move.PULL -> crawl(t / 1.15, t * 0.9, kick = 0.0)
        Move.FIST -> crawl(t / 1.25, t * 0.8) { near, far -> listOfNotNull(near.forearm(), far.forearm()) }
        Move.LONG -> crawl(t / 1.6, t * 0.95, wait = 0.22) { near, far -> listOfNotNull(near.waiting(), far.waiting()) }
        Move.CATCH_UP -> crawl(t / 1.5, t * 0.85, wait = 0.185, meet = 1.0) { near, far -> listOfNotNull(near.waiting(), far.waiting()) }
        Move.BREATHE_3 -> crawl(t / 1.2, t, breath = 3).let { it.with(count = (floor(t / 1.2).toInt() + 1) % 3 + 1) }
        Move.EXHALE -> crawl(t / 1.45, t * 0.85).let { it.with(cue = if (it.body.face.y > -0.7) "شهيق" else "زفير") }
        Move.SIGHT -> sight(t)
        Move.ONE_ARM -> oneArm(t)
        Move.SWITCH -> switch(t)
        Move.SCULL -> scull(t)
        Move.SIDE_KICK -> sideKick(t)
        Move.BOARD_KICK -> boardKick(t)
        Move.BUILD -> build(t)
        Move.DESCEND -> descend(t)
        Move.BACK -> back(t / 1.1, t)
        Move.BACK_CUP -> back(t / 1.35, t * 0.8)
        Move.BACK_FINGER -> back(t / 1.5, t * 0.75, marks = true)
        Move.BACK_KICK -> Frame(supine(HIP to HIP, 0.0, t / 0.7), t * 0.6)
        Move.BACK_636 -> back636(t)
        Move.BREAST -> breast(t)
        Move.FLY -> fly(t)
        Move.MEDLEY -> parts(t, 6.0, Move.FLY, Move.BACK, Move.BREAST, Move.FREE)
        Move.BACK_FREE -> parts(t, 7.0, Move.BACK, Move.FREE)
        Move.BREAST_FREE -> parts(t, 7.0, Move.BREAST, Move.FREE)
        Move.BACK_BREAST -> parts(t, 7.0, Move.BACK, Move.BREAST)
    }

    private fun Frame.with(count: Int = this.count, cue: String = this.cue, part: Int = this.part, way: Double = this.way, effort: Double = this.effort) =
        Frame(body, way, part, count, cue, marks, effort)

    private val STROKES = mapOf(Move.FLY to "فراشة", Move.BACK to "ظهر", Move.BREAST to "صدر", Move.FREE to "حرة")

    private fun parts(t: Double, seconds: Double, vararg moves: Move): Frame {
        val part = floor(t / seconds).toInt()
        val move = moves[part % moves.size]
        return frame(move, t - part * seconds).with(cue = STROKES.getValue(move), part = part, way = t)
    }

    // ---- The body ----

    private val ARM = listOf(0.30, 0.26, 0.18)
    private val LEG = listOf(0.42, 0.40, 0.20)
    private const val SHOULDER = 0.19
    private const val HIP_SIDE = 0.10
    private const val SPINE = 0.50
    private val DOWN = Vec(0.25, -0.95, 0.0).unit()

    /** Round the long axis of the body; a positive [angle] lifts the side of the viewer. */
    private fun Vec.turn(angle: Double) = Vec(x, y * cos(angle) + z * sin(angle), z * cos(angle) - y * sin(angle))

    /**
     * Directions of the limbs are given as for the side of the viewer, so with z outwards. The spine is [height]
     * above the surface; [pitch] lifts the chest and sinks the hips.
     */
    private fun body(
        arms: Pair<List<Vec>, List<Vec>>, legs: Pair<List<Vec>, List<Vec>>, head: Vec, face: Vec,
        roll: Double = 0.0, hipRoll: Double = roll * 0.7, pitch: Double = 0.0, height: Double = -0.07,
    ): Body {
        fun limb(x: Double, side: Double, directions: List<Vec>, sizes: List<Double>, roll: Double): List<Vec> {
            val joint = Vec(x + SPINE / 2, 0.0, side).turn(roll)
            val start = Vec(joint.x * cos(pitch) - joint.y * sin(pitch) - SPINE / 2, height + joint.x * sin(pitch) + joint.y * cos(pitch), joint.z)
            return directions.zip(sizes).runningFold(start) { at, (d, size) ->
                at + (if (side < 0) Vec(d.x, d.y, -d.z) else d).unit().turn(roll) * size
            }
        }
        return Body(
            listOf(limb(0.0, SHOULDER, arms.first, ARM, roll), limb(0.0, -SHOULDER, arms.second, ARM, roll)),
            listOf(limb(-SPINE, HIP_SIDE, legs.first, LEG, hipRoll), limb(-SPINE, -HIP_SIDE, legs.second, LEG, hipRoll)),
            head, face,
        )
    }

    /**
     * One leg of the flutter kick, face down; [turn] counts whole kicks of this leg. The leg goes up straight; on the
     * way down the knee leads and the foot whips. The thigh swings round an angle of [base] degrees below the body.
     */
    private fun kick(turn: Double, size: Double = 1.0, up: Double = 1.0, base: Double = 11.0): List<Vec> {
        val a = 2 * PI * turn
        val thigh = rad(base + size * 11 * sin(a))
        val knee = rad(size * 25) * (0.5 + 0.5 * cos(a - rad(30.0))).pow(1.3)
        val foot = thigh - knee - rad(size * 12) * cos(a + rad(20.0))
        return listOf(thigh, thigh - knee, foot).map { Vec(-cos(it), -up * sin(it), 0.0) }
    }

    private fun flutter(turn: Double, size: Double = 1.0) = kick(turn, size) to kick(turn + 0.5, size)

    // ---- Crawl ----

    /** One arm of the crawl: how far it is in its cycle, and its joints. */
    private class Arm(val phase: Double, val joints: List<Vec>) {
        fun waiting() = joints.last().takeIf { phase < 0.24 }
        fun forearm() = ((joints[1] + joints[2]) * 0.5).takeIf { phase in 0.26..0.56 }
    }

    private const val HIP = 0.57

    /** Upper arm and forearm: reach, high elbow, pull, push to the thigh, and back over the water with the elbow up. */
    private val CRAWL = Path(
        0.00 to listOf(Vec(0.93, 0.10, 0.15), Vec(0.95, -0.28, -0.05)),
        0.10 to listOf(Vec(0.99, -0.05, 0.08), Vec(0.99, -0.06, 0.00)),
        0.20 to listOf(Vec(0.98, -0.10, 0.10), Vec(0.98, -0.18, 0.00)),
        0.30 to listOf(Vec(0.90, -0.22, 0.36), Vec(0.50, -0.86, -0.05)),
        0.40 to listOf(Vec(0.25, -0.62, 0.70), Vec(-0.05, -0.95, -0.35)),
        0.50 to listOf(Vec(-0.55, -0.62, 0.50), Vec(-0.45, -0.86, -0.15)),
        HIP to listOf(Vec(-0.93, -0.22, 0.25), Vec(-0.90, -0.42, 0.00)),
        0.645 to listOf(Vec(-0.82, 0.42, 0.38), Vec(-0.78, -0.52, 0.20)),
        0.735 to listOf(Vec(-0.28, 0.74, 0.62), Vec(-0.08, -0.80, 0.42)),
        0.83 to listOf(Vec(0.38, 0.66, 0.60), Vec(0.60, -0.68, 0.28)),
        0.92 to listOf(Vec(0.80, 0.42, 0.35), Vec(0.88, -0.45, 0.05)),
    )

    /** The hand goes on from the forearm. With [meet] the hands come together in front. */
    private fun crawlArm(phase: Double, meet: Double = 0.0): List<Vec> {
        val u = phase - floor(phase)
        val inward = meet * 0.27 * (if (u < 0.5) 1 - smooth(0.2, 0.34, u) else smooth(0.86, 0.96, u))
        val (upper, fore) = CRAWL.at(u).map { it - Vec(0.0, 0.0, inward) }
        return listOf(upper, fore, fore)
    }

    /** An arm does its half [beats] pulling and the other half coming back; at every beat the arms change over. */
    private fun crawlPhase(beats: Double, wait: Double): Double {
        val cycle = beats / 2
        return cycle - (0.5 - wait) * (1 - cos(2 * PI * cycle)) / 2
    }

    /** 1 when the face is out to breathe, while the arm of that side comes back. */
    private fun breathing(phase: Double, from: Double = 0.42) = (phase - floor(phase)).let { smooth(from, from + 0.24, it) - smooth(0.76, 0.98, it) }

    /** The face looks down; [out] turns it to the side to breathe, [ahead] lifts the eyes. */
    private fun face(out: Double, ahead: Double = 0.0): Vec {
        val angle = rad(104.0) * out
        val y = DOWN.y * (1 - ahead) - 0.1 * ahead
        return Vec(DOWN.x + ahead * 0.75, y * cos(angle), -y * sin(angle)).unit()
    }

    /** The shoulder of the arm that comes back is up, the more the less one arm [wait]s for the other. */
    private fun crawlRoll(near: Double, far: Double, wait: Double = 0.32): Double {
        fun lift(phase: Double) = cos(2 * PI * (phase - 0.84))
        return rad(42.0 + 160 * maxOf(0.0, 0.32 - wait)) * (lift(near) - lift(far)) / 2
    }

    /**
     * [beats] counts the strokes of both arms. An arm is at [wait] of its cycle when the other one enters: little
     * means that it stays in front. [breath] says every how many strokes the swimmer breathes.
     */
    private fun crawl(
        beats: Double, way: Double, wait: Double = 0.32, breath: Int = 2, kick: Double = 1.0, meet: Double = 0.0, ahead: Double = 0.0,
        marks: (Arm, Arm) -> List<Vec> = { _, _ -> emptyList() },
    ): Frame {
        val near = crawlPhase(beats, wait)
        val far = crawlPhase(beats + 1, wait)
        val stroke = floor(beats).toInt()
        val nearBack = stroke % 2 == 1
        val out = if (stroke % breath == 1) breathing(if (nearBack) near else far) else 0.0
        val body = body(
            crawlArm(near, meet) to crawlArm(far, meet), flutter(beats * 1.5, kick),
            Vec(0.25, -0.05 + 0.035 * out + 0.07 * ahead, 0.0), face(if (nearBack) out else -out, ahead), crawlRoll(near, far, wait),
        )
        return Frame(body, way, marks = marks(Arm(near - floor(near), body.arms[0]), Arm(far - floor(far), body.arms[1])))
    }

    private fun oneArm(t: Double): Frame {
        val beats = t / 1.3
        val near = crawlPhase(beats, 0.32)
        val out = breathing(near)
        val body = body(crawlArm(near) to crawlArm(0.12), flutter(beats * 1.5), Vec(0.25, -0.05 + 0.035 * out, 0.0), face(out), crawlRoll(near, 0.12))
        return Frame(body, t * 0.75, marks = listOfNotNull(body.arms[0].last().takeIf { near - floor(near) in 0.46..0.62 }))
    }

    /** Six strokes: two breaths, then the eyes come up before the third one. */
    private fun sight(t: Double): Frame {
        val beats = t / 1.1
        val at = beats % 6
        val ahead = smooth(4.0, 4.45, at) - smooth(4.95, 5.4, at)
        return crawl(beats, t, ahead = ahead).with(count = at.toInt() + 1, cue = if (ahead > 0.5) "شوف قدامك" else "")
    }

    /** Six kicks on the side, then one stroke turns the body to the other side. */
    private fun switch(t: Double): Frame {
        val length = SIX_KICKS + 1.4
        val round = floor(t / length)
        val at = t - round * length
        val beats = round + ease((at - SIX_KICKS) / 1.4, 0.4)
        val (near, far) = resting(beats, 0.15) to resting(beats + 1, 0.15)
        val roll = sideRoll(beats, 64.0)
        val out = if (round % 2 == 1.0) breathing(near, HIP) else 0.0
        val body = body(crawlArm(near) to crawlArm(far), flutter(t / (2 * KICK)), Vec(0.25, -0.06 + 0.035 * out, 0.0), face(out), roll, roll * 0.95, height = -0.09)
        return Frame(body, t * 0.6, count = kicks(at))
    }

    private const val KICK = 0.45
    private const val SIX_KICKS = 6 * KICK

    /** 1 to 6, and 0 after the last kick. */
    private fun kicks(at: Double) = if (at < SIX_KICKS) (at / KICK).toInt() + 1 else 0

    /** For drills that stop: from [front] in one beat to the thigh, where the hand waits, and in the next one back. */
    private fun resting(beats: Double, front: Double, hip: Double = HIP): Double {
        val done = beats - floor(beats)
        return if (floor(beats).toInt() % 2 == 0) front + smooth(0.0, 0.8, done) * (hip - front) else hip + done * (1 + front - hip)
    }

    /** The side with the arm in front is down. The body turns late in the stroke, when the pull is half done. */
    private fun sideRoll(beats: Double, degrees: Double) = -rad(degrees) * cos(PI * (floor(beats) + smooth(0.3, 1.0, beats - floor(beats))))

    private fun scull(t: Double): Frame {
        val sweep = 0.42 * sin(2 * PI * t / 1.3)
        val fore = Vec(0.78, -0.50, 0.10 + sweep)
        val arm = listOf(Vec(0.93, -0.08, 0.28), fore, fore + Vec(0.0, 0.0, sweep * 0.4))
        val body = body(arm to arm, flutter(t / 1.0, 0.7), Vec(0.25, -0.03, 0.0), face(0.0, 0.35))
        return Frame(body, t * 0.35, cue = if (cos(2 * PI * t / 1.3) > 0) "لبرا" else "لداخل", marks = body.arms.map { it.last() })
    }

    private fun sideKick(t: Double): Frame {
        val roll = rad(74.0 + 3 * sin(2 * PI * t / 3.1))
        val body = body(crawlArm(HIP) to crawlArm(0.14), flutter(t / 0.85), Vec(0.25, -0.07, 0.0), Vec(0.05, 0.25, 1.0).unit(), roll, roll, height = -0.10)
        return Frame(body, t * 0.6)
    }

    private fun boardKick(t: Double): Frame {
        val arm = listOf(Vec(0.97, 0.18, -0.06), Vec(0.98, 0.16, -0.06), Vec(0.99, 0.04, -0.04))
        return Frame(body(arm to arm, flutter(t / 0.7), Vec(0.24, 0.07, 0.0), Vec(0.97, -0.12, 0.0).unit(), pitch = rad(5.0), height = -0.09), t * 0.7)
    }

    /** From easy to nearly as fast as possible, and then easy again. */
    private fun build(t: Double): Frame {
        val up = 12.0
        val down = 2.5
        val round = floor(t / (up + down))
        val at = t - round * (up + down)
        val effort = if (at < up) at / up else 1 - (at - up) / down
        // How much of the effort there was so far, over all rounds.
        val spent = round * (up + down) / 2 + if (at < up) at * effort / 2 else up / 2 + (at - up) * (1 + effort) / 2
        return crawl(t * 0.8 + spent * 0.8, t * 0.9 + spent * 0.9, wait = 0.32 + 0.1 * effort).with(effort = effort)
    }

    /** Four repetitions, each one faster than the last. */
    private fun descend(t: Double): Frame {
        val length = 5.0
        val rates = listOf(0.8, 0.95, 1.12, 1.35)
        val rep = floor(t / length).toInt()
        val at = t - rep * length
        val before = (rep / 4) * rates.sum() * length + rates.take(rep % 4).sum() * length
        val beats = before + at * rates[rep % 4]
        return crawl(beats, beats * 1.15, wait = 0.34).with(count = rep % 4 + 1, effort = (rep % 4 + 1) / 4.0)
    }

    // ---- On the back ----

    /** Entry behind the head, pull at the side, push to the thigh, and straight up over the water. */
    private val BACK = Path(
        0.00 to listOf(Vec(0.97, 0.05, 0.20), Vec(0.97, 0.02, 0.18)),
        0.12 to listOf(Vec(0.85, -0.35, 0.40), Vec(0.85, -0.40, 0.30)),
        0.25 to listOf(Vec(0.05, -0.55, 0.83), Vec(0.15, 0.45, 0.88)),
        0.40 to listOf(Vec(-0.60, -0.50, 0.60), Vec(-0.75, -0.10, 0.60)),
        0.50 to listOf(Vec(-0.97, -0.20, 0.15), Vec(-0.95, -0.30, 0.05)),
        0.58 to listOf(Vec(-0.98, 0.10, 0.10), Vec(-0.98, 0.10, 0.05)),
        0.66 to listOf(Vec(-0.72, 0.58, 0.36), Vec(-0.72, 0.58, 0.34)),
        0.78 to listOf(Vec(0.05, 0.80, 0.58), Vec(0.05, 0.80, 0.56)),
        0.90 to listOf(Vec(0.75, 0.52, 0.38), Vec(0.75, 0.52, 0.36)),
    )

    private fun backArm(phase: Double) = BACK.at(phase).let { (upper, fore) -> listOf(upper, fore, fore) }

    /** The head does not move at all; the hips stay just below the surface and the knees too. */
    private fun supine(phases: Pair<Double, Double>, roll: Double, kicks: Double) = body(
        backArm(phases.first) to backArm(phases.second),
        kick(kicks, 0.9, up = -1.0, base = 1.0) to kick(kicks + 0.5, 0.9, up = -1.0, base = 1.0),
        Vec(0.25, -0.05, 0.0), Vec(0.12, 0.99, 0.0).unit(), roll, pitch = rad(5.0), height = -0.11,
    )

    private fun back(beats: Double, way: Double, marks: Boolean = false): Frame {
        val near = beats / 2
        val far = near + 0.5
        val body = supine(near to far, rad(36.0) * cos(2 * PI * (near - 0.78)), beats * 1.5)
        fun enters(phase: Double) = (phase - floor(phase)).let { it > 0.88 || it < 0.08 }
        return Frame(body, way, marks = if (marks) listOfNotNull(body.arms[0].last().takeIf { enters(near) }, body.arms[1].last().takeIf { enters(far) }) else emptyList())
    }

    /** Six kicks on one side, three strokes, six kicks on the other side. */
    private fun back636(t: Double): Frame {
        val strokes = 3.3
        val length = SIX_KICKS + strokes
        val round = floor(t / length)
        val at = t - round * length
        val done = 3 * ease((at - SIX_KICKS) / strokes, 0.12)
        val beats = 3 * round + done
        val body = supine(resting(beats, 0.03, 0.50) to resting(beats + 1, 0.03, 0.50), sideRoll(beats, 48.0), t / (2 * KICK))
        return Frame(body, t * 0.7, count = if (at < SIX_KICKS) kicks(at) else done.toInt().coerceAtMost(2) + 1)
    }

    // ---- Breaststroke and butterfly ----

    /** Out, round, in under the chin, and forward; then the glide. */
    private val BREAST_ARMS = Path(
        0.00 to listOf(Vec(0.97, 0.00, -0.21), Vec(0.97, -0.02, -0.21)),
        0.08 to listOf(Vec(0.96, -0.05, 0.00), Vec(0.96, -0.08, 0.05)),
        0.18 to listOf(Vec(0.80, -0.18, 0.56), Vec(0.80, -0.35, 0.48)),
        0.26 to listOf(Vec(0.58, -0.35, 0.74), Vec(0.40, -0.90, 0.15)),
        0.33 to listOf(Vec(0.30, -0.70, 0.64), Vec(0.45, -0.55, -0.70)),
        0.40 to listOf(Vec(0.20, -0.90, 0.35), Vec(0.85, -0.08, -0.50)),
        0.52 to listOf(Vec(0.78, -0.55, -0.05), Vec(0.96, 0.05, -0.28)),
        0.62 to listOf(Vec(0.97, -0.08, -0.21), Vec(0.97, 0.00, -0.21)),
    )

    /** Heels up, feet out, and round until the legs are closed. Thigh, shin and foot. */
    private val BREAST_LEGS = Path(
        0.00 to listOf(Vec(-1.0, -0.02, -0.04), Vec(-1.0, 0.00, -0.03), Vec(-1.0, -0.02, 0.0)),
        0.28 to listOf(Vec(-1.0, -0.02, -0.04), Vec(-1.0, 0.00, -0.03), Vec(-1.0, -0.02, 0.0)),
        0.38 to listOf(Vec(-0.90, -0.38, 0.20), Vec(-0.72, 0.60, 0.10), Vec(-0.90, 0.30, 0.20)),
        0.47 to listOf(Vec(-0.76, -0.50, 0.42), Vec(-0.55, 0.70, 0.40), Vec(-0.15, -0.10, 0.98)),
        0.55 to listOf(Vec(-0.88, -0.32, 0.36), Vec(-0.80, 0.12, 0.60), Vec(-0.35, -0.35, 0.85)),
        0.62 to listOf(Vec(-0.97, -0.14, 0.18), Vec(-0.97, -0.20, -0.02), Vec(-0.90, -0.40, 0.10)),
        0.70 to listOf(Vec(-1.0, -0.02, -0.04), Vec(-1.0, 0.00, -0.03), Vec(-1.0, -0.02, 0.0)),
    )

    private fun breast(t: Double): Frame {
        val cycle = t / 2.6
        val p = cycle - floor(cycle)
        val up = smooth(0.12, 0.36, p) - smooth(0.42, 0.60, p)
        val pitch = rad(24.0) * up
        val arms = BREAST_ARMS.at(p).let { (upper, fore) -> listOf(upper, fore, fore) }
        val legs = BREAST_LEGS.at(p)
        val head = Vec(-SPINE / 2 + (SPINE / 2 + 0.25) * cos(pitch), -0.07 + (SPINE / 2 + 0.25) * sin(pitch), 0.0)
        val cue = when { p < 0.30 -> "يدين"; p < 0.48 -> "نفس"; p < 0.66 -> "رجلين"; else -> "زلق" }
        // The kick gives the most speed.
        return Frame(body(arms to arms, legs to legs, head, face(0.0, up), pitch = pitch), 0.9 * (t + 2.6 * 0.6 / (2 * PI) * sin(2 * PI * (p - 0.65))), cue = cue)
    }

    /** Entry in front of the shoulders, pull under the body, and both arms low and wide over the water. */
    private val FLY_ARMS = Path(
        0.00 to listOf(Vec(0.97, -0.02, 0.18), Vec(0.97, -0.15, 0.05)),
        0.12 to listOf(Vec(0.95, -0.10, 0.28), Vec(0.92, -0.30, 0.12)),
        0.25 to listOf(Vec(0.68, -0.30, 0.66), Vec(0.35, -0.92, -0.05)),
        0.36 to listOf(Vec(-0.05, -0.60, 0.78), Vec(-0.10, -0.90, -0.42)),
        0.46 to listOf(Vec(-0.65, -0.45, 0.60), Vec(-0.70, -0.68, -0.20)),
        0.53 to listOf(Vec(-0.92, -0.10, 0.38), Vec(-0.92, -0.20, 0.30)),
        0.61 to listOf(Vec(-0.72, 0.42, 0.56), Vec(-0.82, 0.12, 0.56)),
        0.74 to listOf(Vec(-0.05, 0.42, 0.90), Vec(0.02, 0.05, 1.00)),
        0.87 to listOf(Vec(0.70, 0.32, 0.63), Vec(0.85, -0.05, 0.52)),
    )

    private fun fly(t: Double): Frame {
        val cycle = t / 1.9
        val p = cycle - floor(cycle)
        // The chest goes down with the hands and comes up with the pull.
        val wave = cos(2 * PI * (p - 0.55))
        val pitch = rad(3.0 + 13 * wave)
        val height = -0.09 + 0.035 * wave
        val up = smooth(0.28, 0.46, p) - smooth(0.58, 0.78, p)
        val arms = FLY_ARMS.at(p).let { (upper, fore) -> listOf(upper, fore, fore) }
        val legs = kick(2 * (cycle - 0.03) + 0.3, 1.5, base = 12.0)
        val head = Vec(-SPINE / 2 + (SPINE / 2 + 0.25) * cos(pitch), height + (SPINE / 2 + 0.25) * sin(pitch) + 0.02 * up, 0.0)
        return Frame(body(arms to arms, legs to legs, head, face(0.0, up), pitch = pitch, height = height), t * 1.1)
    }

    // ---- Helpers ----

    /** Directions by phase, each cycle from 0 to 1; in between they change smoothly. */
    private class Path(vararg val keys: Pair<Double, List<Vec>>) {
        fun at(phase: Double): List<Vec> {
            val u = phase - floor(phase)
            val i = keys.indexOfLast { it.first <= u }
            fun key(n: Int) = keys[n.mod(keys.size)].let { it.first + n.floorDiv(keys.size) to it.second }
            val (before, from, to, after) = List(4) { key(i - 1 + it) }
            val size = to.first - from.first
            val s = (u - from.first) / size
            return from.second.indices.map { k ->
                val leave = (to.second[k] - before.second[k]) * (size / (to.first - before.first))
                val arrive = (after.second[k] - from.second[k]) * (size / (after.first - from.first))
                (from.second[k] * ((1 + 2 * s) * (1 - s) * (1 - s)) + leave * (s * (1 - s) * (1 - s)) +
                    to.second[k] * (s * s * (3 - 2 * s)) + arrive * (s * s * (s - 1))).unit()
            }
        }
    }

    private fun rad(degrees: Double) = degrees * PI / 180

    /** From 0 at [from] to 1 at [to], without a jerk. */
    private fun smooth(from: Double, to: Double, v: Double): Double {
        val x = ((v - from) / (to - from)).coerceIn(0.0, 1.0)
        return x * x * (3 - 2 * x)
    }

    /** From 0 to 1 with the same speed all the way, except for the start and the end, [soft] of it each. */
    private fun ease(v: Double, soft: Double): Double {
        val x = v.coerceIn(0.0, 1.0)
        val speed = 1 / (1 - soft)
        return when {
            x < soft -> speed * x * x / (2 * soft)
            x > 1 - soft -> 1 - speed * (1 - x) * (1 - x) / (2 * soft)
            else -> speed * (x - soft / 2)
        }
    }
}
