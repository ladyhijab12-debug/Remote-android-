package com.remote.swim.phone

import android.content.res.ColorStateList
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.ContextThemeWrapper
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone

private fun Tone.shape() = GradientDrawable(GradientDrawable.Orientation.TL_BR, ring)

fun MaterialButton.paint(tone: Tone) {
    val shape = tone.shape().apply { cornerRadius = 28 * resources.displayMetrics.density }
    background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, null)
    // The button would draw its own single colour over the gradient.
    backgroundTintList = null
    strokeWidth = 0
    setTextColor(Tone.INK)
}

/** The coloured top of a card, with the card's round corners. */
fun Tone.cardTop(density: Float) = shape().apply {
    val r = 20 * density
    cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
}

fun TextView.paintTitle() {
    paint.shader = LinearGradient(0f, 0f, paint.measureText(text.toString()), 0f, Tone.TITLE, null, Shader.TileMode.CLAMP)
}

fun SpannableStringBuilder.colored(text: String, color: Int): SpannableStringBuilder =
    append(text, ForegroundColorSpan(color), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

/** The sets of a workout, one in a line. */
fun Workout.describe() = SpannableStringBuilder().apply {
    sets.forEachIndexed { n, s ->
        if (n > 0) append("\n")
        dot(s.zone).append("${s.reps} × ${s.distance}م ${s.label}")
        if (s.zone != Zone.EASY) append(" · ${s.zone.title}")
        if (s.restSec > 0) append(" · ").colored("راحة ${s.restSec}ث", Tone.REST.text)
    }
}

/** A round mark; without a [tone] it is grey. */
fun TextView.paintMark(tone: Tone?, text: String) {
    this.text = text
    background = (tone?.shape() ?: GradientDrawable().apply { setColor(context.getColor(R.color.track)) })
        .apply { shape = GradientDrawable.OVAL }
    setTextColor(if (tone != null) Tone.INK else context.getColor(R.color.text))
}

fun SpannableStringBuilder.dot(zone: Zone) = colored("●", Tone.of(zone).dot).append("  ")

fun LinearLayout.addSection(text: String) =
    addView(TextView(ContextThemeWrapper(context, R.style.Section), null, 0, R.style.Section).also { it.text = text }, sectionSpace())

private fun LinearLayout.sectionSpace() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    .apply { topMargin = (22 * resources.displayMetrics.density).toInt() }

/** A number of sessions as it is said. */
fun sessions(n: Int) = when (n) {
    1 -> "حصة وحدة"
    2 -> "جوج حصص"
    in 3..10 -> "$n حصص"
    else -> "$n حصة"
}

/** A number of weeks as it is said. */
fun weeks(n: Int) = when (n) {
    2 -> "جوج أسابيع"
    in 3..10 -> "$n أسابيع"
    else -> "$n أسبوع"
}
