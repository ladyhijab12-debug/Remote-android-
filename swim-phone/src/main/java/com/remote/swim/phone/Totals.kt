package com.remote.swim.phone

import com.remote.swim.core.SwimResult
import com.remote.swim.phone.databinding.ViewTotalsBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything that was ever swum. */
fun ViewTotalsBinding.show(results: List<SwimResult>) {
    val metres = results.sumOf { it.distance }
    val minutes = (results.sumOf { it.durationMs } / 60_000).toInt()
    since.text = results.minOfOrNull { it.startedAt }
        ?.let { "من ${SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(it))} حتى لليوم" }
        ?: "كيتحسبو بوحدهم من بعد كل سباحة"
    // Cut and not rounded: 9975 m are not 10 km yet.
    distance.text = if (metres < 1000) "$metres" else "${metres / 1000}.${metres % 1000 / 100}"
    distanceUnit.text = if (metres < 1000) "متر" else "كلم"
    swims.text = "${results.size}"
    swimsUnit.text = counted(results.size, "سباحة", "سباحات")
    time.text = if (minutes < 60) "$minutes" else "%d:%02d".format(Locale.US, minutes / 60, minutes % 60)
    timeUnit.text = if (minutes < 60) counted(minutes, "دقيقة", "دقائق") else "ساعة"
}

/** Arabic has the plural only after 2 to 10. */
private fun counted(n: Int, one: String, few: String) = if (n in 2..10) few else one
