package com.remote.swim.phone

import android.content.Intent
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Stats
import com.remote.swim.core.SwimResult
import com.remote.swim.core.formatTime
import com.remote.swim.phone.databinding.ActivityHistoryBinding
import com.remote.swim.phone.databinding.RowCardBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryActivity : AppCompatActivity() {
    private lateinit var ui: ActivityHistoryBinding
    private lateinit var store: Store
    private val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        ui.title.paintTitle()
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
        render()
    }

    private fun render() {
        val results = store.results()
        ui.summary.text =
            if (results.isEmpty()) "مازال ما كاين والو. سالي حصة فالساعة وغادي تبان هنا."
            else "عدد الحصص: ${results.size} · المجموع: ${results.sumOf { it.distance }} م"
        ui.charts.visibility = if (results.isEmpty()) View.GONE else View.VISIBLE
        val now = System.currentTimeMillis()
        ui.weeks.show(Stats.weeks(results, now, WEEKS), now, store.weekGoal)
        val records = Stats.records(results)
        ui.recordsTitle.visibility = if (records.isEmpty()) View.GONE else View.VISIBLE
        ui.records.visibility = ui.recordsTitle.visibility
        ui.records.text = SpannableStringBuilder().apply {
            records.forEachIndexed { i, it ->
                if (i > 0) append("\n")
                colored("${it.distance} م", getColor(R.color.distance)).append(": ")
                    .colored(formatTime(it.timeMs), getColor(R.color.time)).append(" · ${dayFormat.format(Date(it.startedAt))}")
            }
        }
        ui.list.removeAllViews()
        results.forEach { r ->
            val card = RowCardBinding.inflate(layoutInflater, ui.list, true)
            card.title.text = SpannableStringBuilder().colored("${r.distance} م", getColor(R.color.distance)).append(" · ${r.name}")
            card.subtitle.text = dateFormat.format(Date(r.startedAt))
            card.detail.text = overview(r)
            card.root.setOnClickListener { showDetail(r) }
        }
    }

    private fun overview(r: SwimResult): CharSequence = SpannableStringBuilder().apply {
        append("الوقت ").colored(formatTime(r.durationMs), getColor(R.color.time))
        append(" · الوتيرة ").colored(formatTime(r.paceMsPer100), getColor(R.color.distance)).append(" لكل 100م")
        if (r.avgHr > 0) append("\n").colored("♥ متوسط ${r.avgHr} · أقصى ${r.maxHr}", getColor(R.color.heart))
    }

    private fun showDetail(r: SwimResult) {
        val text = describe(r)
        MaterialAlertDialogBuilder(this)
            .setTitle(title(r))
            .setMessage(text)
            .setPositiveButton("سد", null)
            .setNegativeButton("شارك") { _, _ -> share(r, text) }
            .setNeutralButton("مسح") { _, _ -> confirmDelete(r) }
            .show()
    }

    private fun title(r: SwimResult) = "${r.distance} م · مسبح ${r.pool} م"

    private fun share(r: SwimResult, text: CharSequence) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${r.name}\n${title(r)}\n${dateFormat.format(Date(r.startedAt))}\n\n$text")
        startActivity(Intent.createChooser(send, "شارك الحصة"))
    }

    private fun describe(r: SwimResult): CharSequence {
        val reps = r.reps.mapIndexed { i, rep ->
            buildString {
                append("${i + 1}. ${rep.label}\n${rep.distance}م فـ ${formatTime(rep.timeMs)}")
                if (rep.targetMs > 0) append(" · الهدف ${formatTime(rep.targetMs)}")
                rep.swolf?.let { append(" · SWOLF $it") }
            }
        }
        return SpannableStringBuilder(overview(r)).append("\n\n" + reps.joinToString("\n\n"))
    }

    private fun confirmDelete(r: SwimResult) {
        MaterialAlertDialogBuilder(this)
            .setMessage("نمسح هاد الحصة؟ ما غاديش ترجع.")
            .setPositiveButton("مسح") { _, _ ->
                store.delete(r)
                render()
            }
            .setNegativeButton("لا", null)
            .show()
    }

    private companion object {
        const val WEEKS = 8
    }
}
