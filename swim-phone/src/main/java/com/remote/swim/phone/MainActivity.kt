package com.remote.swim.phone

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Wearable
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.MAX_POOL
import com.remote.swim.core.MIN_POOL
import com.remote.swim.core.Programs
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.Sync
import com.remote.swim.core.Workout
import com.remote.swim.core.cssPace
import com.remote.swim.core.formatTime
import com.remote.swim.core.parseTime
import com.remote.swim.phone.databinding.ActivityMainBinding
import com.remote.swim.phone.databinding.DialogCssBinding
import com.remote.swim.phone.databinding.RowCardBinding

class MainActivity : AppCompatActivity() {
    private lateinit var ui: ActivityMainBinding
    private lateinit var store: Store

    // The listener service stores the session; this only refreshes the open screen.
    private val dataListener = DataClient.OnDataChangedListener { store.fetchResults { renderWeek() } }

    private val levels by lazy {
        mapOf(
            R.id.beginner to Programs.BEGINNER,
            R.id.intermediate to Programs.INTERMEDIATE,
            R.id.advanced to Programs.ADVANCED,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)

        ui.send.setOnClickListener { send() }
        ui.history.setOnClickListener { startActivity(Intent(this, HistoryActivity::class.java)) }
        ui.cssEdit.setOnClickListener { askCss() }
        ui.addWorkout.setOnClickListener { edit(-1) }
        ui.pool25.setOnClickListener { update { it.copy(pool = 25) } }
        ui.pool50.setOnClickListener { update { it.copy(pool = 50) } }
        ui.poolOther.setOnClickListener { askPool() }
        levels.forEach { (id, workouts) ->
            findViewById<android.view.View>(id).setOnClickListener { chooseLevel(workouts) }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
        Wearable.getDataClient(this).addListener(dataListener)
        store.fetchResults { renderWeek() }
        checkWatch()
    }

    override fun onPause() {
        Wearable.getDataClient(this).removeListener(dataListener)
        super.onPause()
    }

    private fun update(change: (SwimPlan) -> SwimPlan) {
        store.plan = change(store.plan)
        render()
    }

    private fun chooseLevel(workouts: List<Workout>) {
        val current = store.plan.workouts
        if (current == workouts) return render()
        if (current in levels.values) return update { it.copy(workouts = workouts) }
        MaterialAlertDialogBuilder(this)
            .setMessage("هادشي غادي يبدل الحصص اللي عدلتي بالبرنامج الجاهز. نكمل؟")
            .setPositiveButton("بدّل") { _, _ -> update { it.copy(workouts = workouts) } }
            .setNegativeButton("لا", null)
            .setOnDismissListener { render() }
            .show()
    }

    private fun askPool() {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        MaterialAlertDialogBuilder(this)
            .setTitle("شحال طول المسبح بالمتر؟")
            .setView(input)
            .setPositiveButton("سجّل") { _, _ ->
                val pool = input.text.toString().toIntOrNull()
                if (pool != null && pool in MIN_POOL..MAX_POOL) update { it.copy(pool = pool) }
                else toast("خاص الطول يكون بين $MIN_POOL و$MAX_POOL متر")
            }
            .setNegativeButton("لا", null)
            .setOnDismissListener { render() }
            .show()
    }

    private fun askCss() {
        val dialog = DialogCssBinding.inflate(layoutInflater)
        MaterialAlertDialogBuilder(this)
            .setTitle("اختبار CSS")
            .setView(dialog.root)
            .setPositiveButton("حسب") { _, _ ->
                val t400 = parseTime(dialog.t400.text.toString())
                val t200 = parseTime(dialog.t200.text.toString())
                val css = if (t400 != null && t200 != null) cssPace(t400, t200) else null
                if (css != null) update { it.copy(cssSec = css) }
                else toast("الأوقات ما مزيانينش. كتبهم بحال 6:40 و3:10")
            }
            .setNegativeButton("لا", null)
            .show()
    }

    private fun send() = store.sendPlan { ok ->
        toast(if (ok) "تصيفط. الساعة غادي تاخدو ملي تكون قريبة" else "ما تصيفطش. تأكد من تطبيق Galaxy Wearable")
    }

    private fun checkWatch() {
        ui.watchStatus.text = "كنقلب على الساعة…"
        Wearable.getCapabilityClient(this)
            .getCapability(Sync.WATCH_CAPABILITY, CapabilityClient.FILTER_ALL)
            .addOnCompleteListener { task ->
                val nodes = if (task.isSuccessful) task.result.nodes else emptySet()
                val near = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
                ui.watchStatus.text =
                    if (near != null) "الساعة متصلة: ${near.displayName}"
                    else "ما لقيتش التطبيق فالساعة. ثبتو فيها وتأكد من البلوتوث"
            }
    }

    private fun render() {
        val plan = store.plan
        ui.poolGroup.check(when (plan.pool) { 25 -> R.id.pool25; 50 -> R.id.pool50; else -> R.id.poolOther })
        ui.poolOther.text = if (plan.pool == 25 || plan.pool == 50) "آخر" else "${plan.pool} م"
        ui.levelGroup.clearChecked()
        levels.entries.firstOrNull { it.value == plan.workouts }?.let { ui.levelGroup.check(it.key) }
        ui.css.text =
            if (plan.cssSec > 0) "${formatTime(plan.cssSec * 1000L)} لكل 100م. الساعة كتوريك الوقت المستهدف."
            else "مازال ما درتي الاختبار. بلا بيه الساعة ما كتوريش وقت مستهدف."

        ui.workouts.removeAllViews()
        plan.workouts.forEachIndexed { i, w ->
            val card = RowCardBinding.inflate(layoutInflater, ui.workouts, true)
            card.title.text = "${w.name} · ${w.totalDistance(plan.pool)} م"
            card.subtitle.text = w.focus
            card.detail.text = w.sets.joinToString("\n") { s ->
                val rest = if (s.restSec > 0) " · راحة ${s.restSec}ث" else ""
                "${s.reps} × ${s.distance}م ${s.label}$rest"
            }
            card.root.setOnClickListener { edit(i) }
        }
        renderWeek()
    }

    private fun renderWeek() {
        val since = System.currentTimeMillis() - 7 * 24 * 3600_000L
        val week = store.results().filter { it.startedAt >= since }
        ui.weekDistance.text = "${week.sumOf { it.distance }} م"
        ui.weekDetail.text = "آخر 7 أيام · عدد الحصص: ${week.size} · ورك باش تشوف النتائج"
    }

    private fun edit(index: Int) =
        startActivity(Intent(this, EditActivity::class.java).putExtra(EditActivity.EXTRA_INDEX, index))

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
