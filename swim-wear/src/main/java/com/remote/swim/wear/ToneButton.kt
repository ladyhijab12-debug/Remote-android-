package com.remote.swim.wear

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import com.remote.swim.core.Tone

fun Tone.button(context: Context): Drawable {
    val shape = GradientDrawable(GradientDrawable.Orientation.TL_BR, ring).apply {
        cornerRadius = 26 * context.resources.displayMetrics.density
    }
    return RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, null)
}
