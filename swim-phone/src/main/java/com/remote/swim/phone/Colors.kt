package com.remote.swim.phone

import android.content.res.ColorStateList
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.remote.swim.core.Tone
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

fun SpannableStringBuilder.dot(zone: Zone) = colored("●", Tone.of(zone).dot).append("  ")
