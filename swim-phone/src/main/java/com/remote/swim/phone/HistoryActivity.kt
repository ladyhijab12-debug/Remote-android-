package com.remote.swim.phone

import android.content.Intent
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Badge
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.Stats
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Tone
import com.remote.swim.core.Total
import com.remote.swim.core.formatTime
import com.remote.swim.phone.databinding.ActivityHistoryBinding
import com.remote.swim.phone.databinding.RowBadgeBinding
import com.remote.swim.phone.databinding.RowCardBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class HistoryActivity : AppCompatActivity() {
    private lateinit var ui: ActivityHistoryBinding
    private lateinit var store: Store
    private val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val shortFormat = SimpleDateFormat("dd/MM", Locale.US)
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        ui.title.paintTitle()
        ui.measure.addOnButtonCheckedListener { _, _, checked -> if (checked) renderTrend(store.results()) }
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
        render()
    }

    private fun render() {
        val results = store.results()
        val before = store.older.without(results)
        val byHand = store.byHand
        val swims = results + before
        val total = Stats.total(swims) + byHand
        ui.empty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
        ui.charts.visibility = if (total == Total()) View.GONE else View.VISIBLE
        ui.totals.show(results, before, byHand)
        val now = System.currentTimeMillis()
        ui.weeks.show(Stats.weeks(swims, now, WEEKS), now, store.weekGoal)
        renderTrend(results)
        renderBadges(Stats.badges(swims, now, total))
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

    private fun renderTrend(results: List<SwimResult>) {
        val sessions = Stats.comparable(results, TREND)
        val strokes = sessions.filter { it.swolf != null }
        ui.trendPart.visibility = if (sessions.size < 2) View.GONE else View.VISIBLE
        ui.measure.visibility = if (strokes.size < 2) View.GONE else View.VISIBLE
        if (sessions.size < 2) return
        val pool = "مسبح ${sessions.first().pool} م"
        fun days(shown: List<SwimResult>) = shown.map { shortFormat.format(Date(it.startedAt)) }
        if (ui.measure.checkedButtonId == R.id.swolf && strokes.size >= 2) {
            ui.trend.show(days(strokes), strokes.map { it.swolf!! }, Int::toString)
            ui.trendDetail.text = "ثواني الطول + عدد الضربات فيه (SWOLF). ملي كيطلع الخط، كتعوم بمجهود قل. $pool"
        } else {
            ui.trend.show(days(sessions), sessions.map { (it.paceMsPer100 / 1000).toInt() }) { formatTime(it * 1000L) }
            ui.trendDetail.text = "الوقت لكل 100 م. ملي كيطلع الخط، كتعوم أسرع. $pool"
        }
    }

    private fun renderBadges(badges: List<Badge>) {
        ui.badges.removeAllViews()
        for (badge in badges) with(RowBadgeBinding.inflate(layoutInflater, ui.badges, true)) {
            mark.paintMark(Tone.DONE.takeIf { badge.earned }, "★")
            name.text = badge.name
            about.text = if (badge.earned) "تحقق" else "${badge.done} من ${badge.goal}"
            progress.visibility = if (badge.earned) View.INVISIBLE else View.VISIBLE
            progress.max = badge.goal
            progress.progress = badge.done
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
        return SpannableStringBuilder(overview(r)).append(progress(r)).append("\n\n" + reps.joinToString("\n\n"))
    }

    /** SWOLF of the session, and what changed since the last one of its kind. */
    private fun progress(r: SwimResult): CharSequence = SpannableStringBuilder().apply {
        val before = Stats.previous(store.results(), r)
        r.swolf?.let { append("\nالمجهود: SWOLF $it") }
        if (before == null) return@apply
        if (r.swolf != null) before.swolf?.let { append(" (كان $it)") }
        append("\n\nمقارنة مع آخر «${MonthPlan.kind(before.name)}» (${dayFormat.format(Date(before.startedAt))}): ")
        val seconds = ((before.paceMsPer100 - r.paceMsPer100) / 1000).toInt()
        when {
            seconds > 0 -> colored("أسرع بـ $seconds ث", Tone.ENDURANCE.text).append(" لكل 100 م")
            seconds < 0 -> append("أبطأ بـ ${abs(seconds)} ث لكل 100 م")
            else -> append("نفس الوتيرة")
        }
    }

    private fun confirmDelete(r: SwimResult) {
        MaterialAlertDialogBuilder(this)
            .setMessage("نمسح هاد الحصة؟ ما غاديش ترجع.")
            .setPositiveButton("مسح") { _, _ ->
                store.delete(r)
                render()
                lifecycleScope.launch { Health(this@HistoryActivity).sync() }
            }
            .setNegativeButton("لا", null)
            .show()
    }

    private companion object {
        const val WEEKS = 8
        const val TREND = 12
    }
}
