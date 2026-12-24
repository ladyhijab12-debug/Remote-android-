package com.remote.swim.core

/** What the swimmer should feel on the wrist. */
enum class Cue {
    SWIM, REST, GET_READY, FINISHED,

    /** Another 100 m of a free swim. */
    MARK,

    /** The time goal of a free swim is reached. */
    GOAL,
}

sealed interface Step {
    /** [targetLengths] is 0 for a free swim, which never ends by itself. */
    data class Swim(
        val label: String,
        val rep: Int,
        val reps: Int,
        val targetLengths: Int,
        val targetMs: Long,
        val zone: Zone = Zone.EASY,
    ) : Step

    /** [durationMs] is 0 for an open rest, which lasts until the swimmer goes again. */
    data class Rest(val durationMs: Long) : Step
}

/**
 * Walks through a workout. All times are on one monotonic clock (elapsed realtime on the watch).
 *
 * The sensor reports a length only after the turn, and sometimes late or not at all, so events carry
 * the time at which they happened, and [press] always lets the swimmer say "I touched the wall".
 */
class SwimEngine(
    private val workout: Workout,
    private val pool: Int,
    cssSec: Int,
    private val startedAtWallClock: Long,
    startMs: Long,
    countdownMs: Long = 0,
) {
    private class Record(val step: Step.Swim, val startMs: Long, val lengths: Int, val timeMs: Long, var strokes: Int)

    private val steps = mutableListOf<Step>()
    private val records = mutableListOf<Record>()
    private val cues = mutableListOf<Cue>()
    private var index = 0
    private var stepStart = startMs
    private var sessionStart = startMs
    private var strokes = 0
    private var readyCueGiven = false
    private var pausedAt: Long? = null
    private var endedAt: Long? = null
    private var hrSum = 0L
    private var hrCount = 0
    private var hrMax = 0
    private var lastLengthAt = 0L
    private var goalReached = false

    /** When the sensor, not the button, ended the last repetition. */
    private var sensorEndedAt: Long? = null

    /** Faster than 0.4 s per metre is beyond the world record: such a length belongs to the previous step. */
    private val minLengthMs = pool * 400L

    var lengths = 0
        private set
    var heartRate = 0
        private set

    init {
        if (countdownMs > 0) steps += Step.Rest(countdownMs) else cues += Cue.SWIM
        if (workout.isFree) {
            steps += Step.Swim(workout.name, 1, 1, 0, 0)
        } else {
            for (set in workout.sets) {
                val n = lengthsFor(set.distance, pool)
                val offset = set.zone.offsetSec
                val target = if (cssSec > 0 && offset != null) (cssSec + offset) * 10L * n * pool else 0L
                for (rep in 1..set.reps) {
                    steps += Step.Swim(set.label, rep, set.reps, n, target, set.zone)
                    if (set.restSec > 0) steps += Step.Rest(set.restSec * 1000L)
                }
            }
            if (steps.last() is Step.Rest) steps.removeAt(steps.lastIndex)
        }
    }

    val step: Step get() = steps[index]
    val nextSwim: Step.Swim? get() = steps.drop(index + 1).firstOrNull { it is Step.Swim } as Step.Swim?
    val isCountdown: Boolean get() = index == 0 && step is Step.Rest

    val goalMs: Long get() = workout.goalSec * 1000L

    /** The repetition swum last, for the rest screen. */
    val lastRep: RepResult? get() = records.lastOrNull { it.lengths > 0 }?.toResult()

    /** How late (positive) or early the last counted length was against the target pace; null without a target. */
    val behindTargetMs: Long?
        get() {
            val s = step as? Step.Swim ?: return null
            if (s.targetMs <= 0 || s.targetLengths <= 0 || lengths == 0 || lastLengthAt <= stepStart) return null
            return lastLengthAt - stepStart - s.targetMs * lengths / s.targetLengths
        }

    val isPaused: Boolean get() = pausedAt != null
    val isFinished: Boolean get() = endedAt != null
    val canUndo: Boolean get() = !isFinished && step is Step.Rest && records.isNotEmpty()

    /** Finished repetitions plus the lengths of the current one. */
    val distance: Int
        get() = (records.sumOf { it.lengths } + if (step is Step.Swim && !isFinished) lengths else 0) * pool

    fun stepElapsed(now: Long): Long = maxOf(0, clock(now) - stepStart)
    fun totalElapsed(now: Long): Long = maxOf(0, clock(now) - sessionStart)
    fun restLeft(now: Long): Long = (step as? Step.Rest)?.let { maxOf(0, it.durationMs - stepElapsed(now)) } ?: 0

    fun drainCues(): List<Cue> = cues.toList().also { cues.clear() }

    /** Moves out of a rest whose time is over. Call it a few times per second. */
    fun tick(now: Long) {
        if (isPaused || isFinished) return
        if (workout.goalSec > 0 && !goalReached && !isCountdown && now - sessionStart >= workout.goalSec * 1000L) {
            goalReached = true
            cues += Cue.GOAL
        }
        val rest = step as? Step.Rest ?: return
        if (rest.durationMs == 0L) return
        val left = rest.durationMs - (now - stepStart)
        if (left <= 0) {
            enter(index + 1, stepStart + rest.durationMs)
        } else if (left <= 3000 && !readyCueGiven) {
            readyCueGiven = true
            cues += Cue.GET_READY
        }
    }

    /** The sensor counted [count] lengths, the last of them ending at [atMs] and reported at [now]. */
    fun onLengths(count: Int, atMs: Long, now: Long = atMs) {
        if (isFinished || inPause(atMs)) return
        tick(atMs)
        repeat(count) {
            val swim = step as? Step.Swim ?: return
            if (isFinished) return
            if (lengths == 0 && atMs - stepStart < minLengthMs) return
            val before = distance
            lengths++
            lastLengthAt = atMs
            if (workout.isFree && distance / MARK_EVERY > before / MARK_EVERY) cues += Cue.MARK
            if (swim.targetLengths > 0 && lengths >= swim.targetLengths) {
                complete(swim, lengths, atMs)
                sensorEndedAt = now
            }
        }
    }

    fun onStrokes(count: Int, atMs: Long) {
        if (isFinished || inPause(atMs)) return
        if (step is Step.Swim && atMs >= stepStart) strokes += count
        else records.lastOrNull()?.let { if (atMs <= it.startMs + it.timeMs) it.strokes += count }
    }

    fun onHeartRate(bpm: Int) {
        if (isFinished || bpm <= 0) return
        heartRate = bpm
        hrSum += bpm
        hrCount++
        hrMax = maxOf(hrMax, bpm)
    }

    /**
     * The button: "I arrived" while swimming, "I go now" while resting.
     *
     * Two presses mean something else than what the step says and are dropped: "I arrived" just after
     * the sensor noticed the same wall, and "I go now" just after the rest ended by itself.
     */
    fun press(now: Long) {
        if (isPaused || isFinished) return
        tick(now)
        val ended = sensorEndedAt
        if (step is Step.Rest && ended != null && now - ended < SAME_WALL_MS) return
        if (step is Step.Swim && index > 0 && lengths == 0 && now - stepStart < JUST_LEFT_MS) return
        when (val s = step) {
            is Step.Swim -> {
                if (workout.isFree) {
                    steps += Step.Rest(0)
                    steps += s.copy(rep = s.rep + 1, reps = s.rep + 1)
                }
                // The swimmer knows better than the sensor: a planned repetition counts in full.
                complete(s, if (s.targetLengths > 0) s.targetLengths else lengths, now)
            }
            is Step.Rest -> enter(index + 1, now)
        }
    }

    /** Goes back into the last repetition when the watch counted one length too many. */
    fun undo() {
        if (!canUndo) return
        val r = records.removeAt(records.lastIndex)
        index--
        stepStart = r.startMs
        lengths = maxOf(0, r.lengths - 1)
        strokes = r.strokes
        lastLengthAt = stepStart
        sensorEndedAt = null
    }

    fun pause(now: Long) {
        if (!isPaused && !isFinished) pausedAt = now
    }

    fun resume(now: Long) {
        val from = pausedAt ?: return
        stepStart += now - from
        lastLengthAt += now - from
        sessionStart += now - from
        pausedAt = null
    }

    fun finish(now: Long) {
        if (isFinished) return
        val at = clock(now)
        (step as? Step.Swim)?.let { if (lengths > 0) records += record(it, lengths, at) }
        end(at)
    }

    /** The session so far; also valid before the end, so it can be saved as a checkpoint. */
    fun result(now: Long) = SwimResult(
        startedAt = startedAtWallClock,
        name = workout.name,
        pool = pool,
        durationMs = totalElapsed(now),
        avgHr = if (hrCount > 0) (hrSum / hrCount).toInt() else 0,
        maxHr = hrMax,
        reps = records.filter { it.lengths > 0 }.map { it.toResult() },
    )

    private fun Record.toResult() =
        RepResult(step.label, lengths * pool, lengths, timeMs, strokes, step.targetMs)

    private fun clock(now: Long) = endedAt ?: pausedAt ?: now
    private fun inPause(atMs: Long) = pausedAt?.let { atMs >= it } ?: false
    private fun record(s: Step.Swim, n: Int, atMs: Long) = Record(s, stepStart, n, atMs - stepStart, strokes)

    private fun complete(s: Step.Swim, n: Int, atMs: Long) {
        records += record(s, n, atMs)
        if (index == steps.lastIndex) end(atMs) else enter(index + 1, atMs)
    }

    private fun enter(i: Int, atMs: Long) {
        // The countdown is not part of the session.
        if (isCountdown) sessionStart = atMs
        index = i
        stepStart = atMs
        lengths = 0
        strokes = 0
        readyCueGiven = false
        sensorEndedAt = null
        cues += if (step is Step.Swim) Cue.SWIM else Cue.REST
    }

    private fun end(atMs: Long) {
        endedAt = atMs
        pausedAt = null
        cues += Cue.FINISHED
    }

    private companion object {
        const val MARK_EVERY = 100
        const val SAME_WALL_MS = 3000L
        const val JUST_LEFT_MS = 3000L
    }
}
