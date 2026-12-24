package com.remote.swim.core

/**
 * The colours of both apps. Each one always means the same: how hard the swimming is, resting, or ending.
 * All of them are bright enough for [INK] on top and for themselves on black.
 */
enum class Tone(vararg colors: Long) {
    EASY(0xFF22D3EE, 0xFF4C8DFF),
    ENDURANCE(0xFFB6F23C, 0xFF10D9A0),
    THRESHOLD(0xFFFFD43B, 0xFFFF8A1F),
    HARD(0xFFFF9A5B, 0xFFFF5A4D),
    SPRINT(0xFFFF7AC0, 0xFFFF4796),
    REST(0xFFC4B0FF, 0xFF8C8CFF),
    STOP(0xFFFF8585, 0xFFFF5468),
    DONE(0xFF22D3EE, 0xFF10D9A0, 0xFFB6F23C, 0xFFFFD43B, 0xFFFF8A1F, 0xFFFF4796, 0xFF8C8CFF, 0xFF22D3EE);

    /** The gradient, as Android colour numbers. */
    val ring: IntArray = colors.map(Long::toInt).toIntArray()

    /** For text on black. */
    val text: Int get() = ring[0]

    /** For a small mark: these stay apart from each other even for colour-blind eyes. */
    val dot: Int get() = if (this == THRESHOLD || this == HARD) ring[0] else ring[1]

    companion object {
        /** Text on a coloured button. */
        const val INK = 0xFF06141A.toInt()

        /** For the name of the app. */
        val TITLE: IntArray = DONE.ring.copyOf(4)

        fun of(zone: Zone) = when (zone) {
            Zone.EASY -> EASY
            Zone.ENDURANCE -> ENDURANCE
            Zone.THRESHOLD -> THRESHOLD
            Zone.HARD -> HARD
            Zone.SPRINT -> SPRINT
        }

        /** A workout has the colour of its hardest part; endurance only counts when it is a good share. */
        fun of(workout: Workout): Tone {
            if (workout.goalSec > 0) return ENDURANCE
            val hardest = workout.sets.maxOfOrNull { it.zone } ?: Zone.EASY
            val share = workout.sets.filter { it.zone == hardest }.sumOf { it.reps * it.distance }
            val total = workout.sets.sumOf { it.reps * it.distance }
            return if (hardest == Zone.ENDURANCE && share * 3 < total) EASY else of(hardest)
        }
    }
}
