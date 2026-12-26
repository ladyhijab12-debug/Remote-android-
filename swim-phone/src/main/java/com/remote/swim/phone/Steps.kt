package com.remote.swim.phone

import android.view.View
import com.remote.swim.core.Tone
import com.remote.swim.phone.databinding.RowStepBinding

/** One step of a guide has its [number] until it is done. */
fun RowStepBinding.done(done: Boolean, number: String) = mark.paintMark(Tone.ENDURANCE.takeIf { done }, if (done) "✓" else number)

/** What to do in this step, and the button for it. Either may be missing. */
fun RowStepBinding.show(text: String?, action: String?, onClick: () -> Unit) {
    about.text = text
    about.visibility = if (text != null) View.VISIBLE else View.GONE
    button.text = action
    button.visibility = if (action != null) View.VISIBLE else View.GONE
    button.isEnabled = true
    button.paint(Tone.ENDURANCE)
    button.setOnClickListener { onClick() }
}
