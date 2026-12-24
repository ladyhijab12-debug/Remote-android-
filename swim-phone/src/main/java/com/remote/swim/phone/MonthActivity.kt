package com.remote.swim.phone

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Wearable
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Month
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone
import com.remote.swim.core.estimateSec
import com.remote.swim.core.formatTime
import com.remote.swim.core.planPace
import com.remote.swim.phone.databinding.ActivityMonthBinding
import com.remote.swim.phone.databinding.RowLineBinding

/** The month of 30 sessions: before the start a preview for each level, then the progress. */
class MonthActivity : AppCompatActivity() {
    private lateinit var ui: ActivityMonthBinding
    private lateinit var store: Store
    private var level = MonthPlan.Level.MEDIUM
    private val dataListener = DataClient.OnDataChangedListener { store.fetchResults(::render) }

    private val levels = mapOf(
        R.id.light to MonthPlan.Level.LIGHT, R.id.medium to MonthPlan.Level.MEDIUM, R.id.strong to MonthPlan.Level.STRONG,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMonthBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        ui.title.paintTitle()
        ui.start.paint(Tone.ENDURANCE)
        ui.progress.setIndicatorColor(Tone.ENDURANCE.text)
        level = store.month?.level ?: level
        ui.levels.check(levels.entries.first { it.value == level }.key)
        ui.levels.addOnButtonCheckedListener { _, id, checked -> if (checked) chooseLevel(levels.getValue(id)) }
        ui.start.setOnClickListener { start() }
        ui.stop.setOnClickListener { confirmStop() }
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
        render()
        Wearable.getDataClient(this).addListener(dataListener)
    }

    override fun onPause() {
        Wearable.getDataClient(this).removeListener(dataListener)
        super.onPause()
    }

    private fun chooseLevel(new: MonthPlan.Level) {
        level = new
        store.month?.takeIf { it.level != new }?.let {
            store.month = it.at(new, store.results())
            toast("تبدل المستوى ديال الحصص الجاية. صيفطهم للساعة")
        }
        render()
    }

    private fun start() {
        val month = store.month
        if (month == null || month.next(store.results()).isEmpty()) store.startMonth(level)
        sendToWatch(store)
        render()
    }

    private fun confirmStop() {
        MaterialAlertDialogBuilder(this)
            .setMessage("نوقفو برنامج الشهر؟ الحصص اللي عمتي كيبقاو فالنتائج، والباقي كيتحيد من الساعة.")
            .setPositiveButton("وقف") { _, _ ->
                store.month = null
                sendToWatch(store)
                render()
            }
            .setNegativeButton("لا", null)
            .show()
    }

    private fun render() {
        val month = store.month
        val results = store.results()
        val pool = store.plan.pool
        val sessions = month?.sessions ?: MonthPlan.sessions(level, store.months)
        val swum = month?.swum(results).orEmpty()
        val done = month?.done(results).orEmpty()
        val next = month?.next(results)?.firstOrNull()?.let { MonthPlan.number(it.name) }

        ui.running.visibility = if (month != null) View.VISIBLE else View.GONE
        ui.stop.visibility = ui.running.visibility
        ui.progressText.text = if (next == null) "كملتي الشهر. تبارك الله" else "درتي ${done.size} من ${MonthPlan.SIZE}"
        ui.progress.progress = done.size
        val pace = swum[MonthPlan.SIZE]?.let(MonthPlan::testPace)
        ui.progressDetail.text = when {
            pace != null -> "الوتيرة الجديدة ديالك من الاختبار: ${formatTime(pace * 1000L)} لكل 100 م"
            next == null -> "الشهر الجاي كيجيب حصص جديدة"
            else -> "الساعة فيها ديما الحصص السبعة الجاية. ملي تسالي وحدة، كيبانو بوحدهم الجداد."
        }
        ui.usePace.visibility = if (pace != null && pace != store.plan.cssSec) View.VISIBLE else View.GONE
        ui.usePace.setOnClickListener {
            store.plan = store.plan.copy(cssSec = pace ?: return@setOnClickListener)
            sendToWatch(store)
            render()
        }
        ui.start.text = when {
            month == null -> "بدا الشهر وصيفطو للساعة"
            next == null -> "بدا شهر جديد وصيفطو للساعة"
            else -> "صيفط الحصص الجاية للساعة"
        }

        val pacing = planPace(store.plan.cssSec)
        fun minutes(w: Workout) = (w.estimateSec(pacing) + 30) / 60
        val metres = sessions.sumOf { it.metres }
        fun share(vararg zones: Zone) = sessions.sumOf { w -> w.sets.filter { it.zone in zones }.sumOf { it.reps * it.distance } } * 100 / metres
        val threshold = share(Zone.THRESHOLD)
        val fast = share(Zone.HARD, Zone.SPRINT)
        ui.levelDetail.text = "تقريبا ${metres / sessions.size / 50 * 50} م و${sessions.sumOf(::minutes) / sessions.size} دقيقة فالحصة\n" +
            "التوازن: هوائي وتحمل ${100 - threshold - fast}% · عتبة $threshold% · سرعة $fast%"

        ui.sessions.removeAllViews()
        sessions.chunked(MonthPlan.WEEK).forEachIndexed { week, part ->
            val title = when (week) {
                3 -> "الأسبوع 4: خفيف"
                4 -> "آخر جوج حصص"
                else -> "الأسبوع ${week + 1}"
            }
            ui.sessions.addSection("$title · ${part.sumOf { it.totalDistance(pool) }} م")
            part.forEachIndexed { i, w ->
                val n = week * MonthPlan.WEEK + i + 1
                with(RowLineBinding.inflate(layoutInflater, ui.sessions, true)) {
                    mark.paintMark(Tone.of(w).takeIf { n !in done }, if (n in done) "✓" else "$n")
                    name.text = MonthPlan.kind(w.name)
                    about.text = "${w.totalDistance(pool)} م · ${minutes(w)} د · ${w.focus}"
                    if (n in done) name.setTextColor(getColor(R.color.text_dim))
                    if (n == next) {
                        root.setBackgroundResource(R.drawable.bg_card)
                        name.text = SpannableStringBuilder(name.text).append(" · ").colored("الجاية", getColor(R.color.brand))
                    }
                    root.setOnClickListener { show(w, n, month?.takeIf { n !in swum }) }
                }
            }
        }
    }

    /** [month] is given when the session can still be ticked off by hand. */
    private fun show(w: Workout, n: Int, month: Month?) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("${w.name} · ${w.totalDistance(store.plan.pool)} م")
            .setMessage(SpannableStringBuilder("${w.focus}\n\n").append(w.describe()))
            .setPositiveButton("سد", null)
        if (month != null) {
            val marked = n in month.marked
            dialog.setNegativeButton(if (marked) "مازال ما درتهاش" else "درتها") { _, _ ->
                store.month = month.copy(marked = if (marked) month.marked - n else month.marked + n)
                store.sendPlan {}
                render()
            }
        }
        dialog.show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
