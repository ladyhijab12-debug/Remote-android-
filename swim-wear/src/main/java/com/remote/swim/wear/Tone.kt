package com.remote.swim.wear

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone

/**
 * The colours of the watch. Each one always means the same: how hard the swimming is, resting, or ending.
 * All of them are bright enough for [INK] on top and for themselves on black.
 */
enum class Tone(start: String, end: String, vararg more: String) {
    EASY("#22D3EE", "#4C8DFF"),
    ENDURANCE("#B6F23C", "#10D9A0"),
    THRESHOLD("#FFD43B", "#FF8A1F"),
    HARD("#FF9A5B", "#FF5A4D"),
    SPRINT("#FF7AC0", "#FF4796"),
    REST("#C4B0FF", "#8C8CFF"),
    STOP("#FF8585", "#FF5468"),
    DONE("#22D3EE", "#10D9A0", "#B6F23C", "#FFD43B", "#FF8A1F", "#FF4796", "#8C8CFF", "#22D3EE");

    val ring: IntArray = (listOf(start, end) + more).map(Color::parseColor).toIntArray()

    /** For text on black. */
    val text: Int = ring[0]

    fun button(context: Context): Drawable {
        val shape = GradientDrawable(GradientDrawable.Orientation.TL_BR, ring).apply {
            cornerRadius = 26 * context.resources.displayMetrics.density
        }
        return RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, null)
    }

    companion object {
        /** Text on a coloured button. */
        val INK = Color.parseColor("#06141A")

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
