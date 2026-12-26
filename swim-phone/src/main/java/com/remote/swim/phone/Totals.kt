package com.remote.swim.phone

import android.content.Intent
import com.remote.swim.core.Stats
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Total
import com.remote.swim.phone.databinding.ViewTotalsBinding
import java.util.Locale

/** Everything that was ever swum: with this app, and [before] it. Of what the user wrote [byHand] only the sum is known. */
fun ViewTotalsBinding.show(own: List<SwimResult>, before: List<SwimResult> = emptyList(), byHand: Total = Total()) {
    val known = own + before
    since.text = when {
        byHand != Total() -> "مع اللي سبحت قبل هاد التطبيق"
        known.isEmpty() -> "كيتحسبو بوحدهم من بعد كل سباحة"
        else -> "من ${day(known.minOf { it.startedAt })} حتى لليوم"
    }
    listOf(distance to distanceUnit, swims to swimsUnit, time to timeUnit).zip((Stats.total(known) + byHand).numbers()) { (view, unitView), (number, unit) ->
        view.text = number
        unitView.text = unit
    }
    older.text = (if (before.isEmpty() && byHand == Total()) "زيد" else "بدل") + " السباحات اللي سبحت قبل"
    older.setOnClickListener { it.context.startActivity(Intent(it.context, OlderActivity::class.java)) }
}

/** The metres, the swims and the time, each with its unit. */
private fun Total.numbers() = listOf(
    // Cut and not rounded: 9975 m are not 10 km yet.
    if (metres < 1000) "$metres" to "متر" else "${metres / 1000}.${metres % 1000 / 100}" to "كلم",
    "$swims" to counted(swims, "سباحة", "سباحات"),
    if (minutes < 60) "$minutes" to counted(minutes, "دقيقة", "دقائق") else "%d:%02d".format(Locale.US, minutes / 60, minutes % 60) to "ساعة",
)

/** The same in one line, without what is not known. */
fun Total.said() = numbers().filter { (number, _) -> number != "0" }.joinToString(" · ") { (number, unit) -> "$number $unit" }

/** Arabic has the plural only after 2 to 10. */
private fun counted(n: Int, one: String, few: String) = if (n in 2..10) few else one
