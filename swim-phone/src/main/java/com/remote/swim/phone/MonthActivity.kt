package com.remote.swim.phone

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Wearable
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Lesson
import com.remote.swim.core.Month
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone
import com.remote.swim.core.formatTime
import com.remote.swim.core.toDate
import com.remote.swim.phone.databinding.ActivityMonthBinding
import com.remote.swim.phone.databinding.RowLineBinding
import java.time.DayOfWeek
import java.time.LocalDate

/** The month of sessions: before the start a preview for each level, then the progress. The days are chosen here too. */
class MonthActivity : AppCompatActivity() {
    private lateinit var ui: ActivityMonthBinding
    private lateinit var store: Store
    private var level = MonthPlan.Level.MEDIUM
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) chooseReminder(true) else toast("باش يذكرك، شعل الإشعارات ديال التطبيق فإعدادات التليفون")
    }
    private val dataListener = DataClient.OnDataChangedListener { store.fetchResults(::render) }

    private val levels = mapOf(
        R.id.light to MonthPlan.Level.LIGHT, R.id.medium to MonthPlan.Level.MEDIUM, R.id.strong to MonthPlan.Level.STRONG,
    )

    /** From Monday on. */
    private val days = listOf(R.id.monday, R.id.tuesday, R.id.wednesday, R.id.thursday, R.id.friday, R.id.saturday, R.id.sunday)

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
        store.days.forEach { ui.days.check(days[it.ordinal]) }
        ui.days.addOnButtonCheckedListener { _, id, checked ->
            val day = DayOfWeek.of(days.indexOf(id) + 1)
            store.days = if (checked) store.days + day else store.days - day
            if (store.days.isEmpty()) store.reminder = false
            Reminder.set(this)
            render()
        }
        ui.remind.setOnClickListener { chooseReminder(ui.remind.isChecked) }
        ui.remindTime.setOnClickListener { askTime() }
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
            store.sendPlan {}
            toast("تبدل المستوى ديال الحصص الجاية، وكيوصلو للساعة بوحدهم")
        }
        render()
    }

    private fun chooseReminder(on: Boolean) {
        val allowed = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        when {
            on && store.days.isEmpty() -> toast("اختار الأيام هما الأولين")
            on && !allowed -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> store.reminder = on
        }
        Reminder.set(this)
        render()
    }

    private fun askTime() {
        val time = store.remindTime
        TimePickerDialog(this, { _, hour, minute ->
            store.remindTime = hour * 60 + minute
            Reminder.set(this)
            render()
        }, time / 60, time % 60, true).show()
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
        val running = store.month
        // Before the start: how it would be from today on.
        val month = running ?: Month(level, store.months, now())
        val results = store.results()
        val pool = store.plan.pool
        val done = month.done(results)
        val next = month.next(results).firstOrNull()?.let { MonthPlan.number(it.name) }
        val agenda = month.agenda(results, store.days, today(), zone)

        ui.running.visibility = if (running != null) View.VISIBLE else View.GONE
        ui.stop.visibility = ui.running.visibility
        ui.progressText.text = if (next == null) "كملتي الشهر. تبارك الله" else "درتي ${done.size} من ${MonthPlan.SIZE}"
        ui.progress.progress = done.size
        val pace = month.swum(results)[MonthPlan.SIZE]?.let(MonthPlan::testPace)
        ui.progressDetail.text = when {
            pace != null -> "الوتيرة الجديدة ديالك من الاختبار: ${formatTime(pace * 1000L)} لكل 100 م"
            next == null -> "الشهر الجاي كيجيب حصص جديدة"
            else -> "الساعة فيها ديما الحصص الربعة الجاية. ملي تسالي وحدة، كيبانو بوحدهم الجداد."
        }
        ui.usePace.visibility = if (pace != null && pace != store.plan.cssSec) View.VISIBLE else View.GONE
        ui.usePace.setOnClickListener {
            store.plan = store.plan.copy(cssSec = pace ?: return@setOnClickListener)
            sendToWatch(store)
            render()
        }
        ui.start.text = when {
            running == null -> "بدا الشهر وصيفطو للساعة"
            next == null -> "بدا شهر جديد وصيفطو للساعة"
            else -> "صيفط الحصص الجاية للساعة"
        }

        fun minutes(w: Workout) = Lesson.minutes(w, store.plan.cssSec)
        val sessions = month.sessions
        val metres = sessions.sumOf { it.metres }
        fun share(vararg zones: Zone) = sessions.sumOf { w -> w.sets.filter { it.zone in zones }.sumOf { it.reps * it.distance } } * 100 / metres
        val threshold = share(Zone.THRESHOLD)
        val fast = share(Zone.HARD, Zone.SPRINT)
        ui.levelDetail.text = "تقريبا ${metres / sessions.size / 50 * 50} م و${sessions.sumOf(::minutes) / sessions.size} دقيقة فالحصة\n" +
            "التوازن: هوائي وتحمل ${100 - threshold - fast}% · عتبة $threshold% · سرعة $fast%"

        ui.daysDetail.text = when {
            store.days.isEmpty() -> "اختار الأيام اللي كتمشي فيهم للمسبح، وكل حصة كتاخد التاريخ ديالها."
            next == null -> "هاد الأيام كيبقاو للشهر الجاي."
            else -> "آخر حصة: ${agenda.values.last().said()}. إلا فاتك شي نهار، التواريخ كيتبدلو بوحدهم."
        }
        ui.remind.isChecked = store.reminder
        ui.remindTime.text = clock(store.remindTime)
        ui.calendar.marks = marks(month, results, agenda)
        ui.calendar.visibility = if (ui.calendar.marks.isEmpty()) View.GONE else View.VISIBLE

        ui.sessions.removeAllViews()
        sessions.chunked(MonthPlan.WEEK).forEachIndexed { week, part ->
            ui.sessions.addSection("الأسبوع ${week + 1}${if (week == 3) ": خفيف" else ""} · ${part.sumOf { it.totalDistance(pool) }} م")
            part.forEachIndexed { i, w ->
                val n = week * MonthPlan.WEEK + i + 1
                with(RowLineBinding.inflate(layoutInflater, ui.sessions, true)) {
                    mark.paintMark(Tone.of(w).takeIf { n !in done }, if (n in done) "✓" else "$n")
                    name.text = MonthPlan.kind(w.name)
                    about.text = "${w.totalDistance(pool)} م · ${minutes(w)} د · ${w.focus}"
                    if (n in done) name.setTextColor(getColor(R.color.text_dim))
                    agenda[n]?.let {
                        day.text = it.said("\n")
                        day.visibility = View.VISIBLE
                    }
                    if (n == next) {
                        root.setBackgroundResource(R.drawable.bg_card)
                        name.text = SpannableStringBuilder(name.text).append(" · ").colored("الجاية", getColor(R.color.brand))
                    }
                    root.setOnClickListener { open(w) }
                }
            }
        }
    }

    /** Every swim, also outside the month, and the sessions that come. */
    private fun marks(month: Month, results: List<SwimResult>, agenda: Map<Int, LocalDate>): Map<LocalDate, SessionCalendar.Mark> {
        fun mark(n: Int, done: Boolean) = month.sessions[n - 1].let { w ->
            SessionCalendar.Mark(Tone.of(w), done, "${if (done) "درتي" else "الجاية"} ${w.name}") { open(w) }
        }
        val others = results.associate {
            it.startedAt.toDate(zone) to SessionCalendar.Mark(Tone.EASY, true, "درتي ${it.name}") { startActivity(Intent(this, HistoryActivity::class.java)) }
        }
        val swims = month.marked.filterValues { it > 0 } + month.swum(results).mapValues { it.value.startedAt }
        return agenda.entries.associate { (n, date) -> date to mark(n, false) } + others +
            swims.entries.associate { (n, at) -> at.toDate(zone) to mark(n, true) }
    }

    private fun open(w: Workout) = startActivity(SessionActivity.intent(this, w))

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
