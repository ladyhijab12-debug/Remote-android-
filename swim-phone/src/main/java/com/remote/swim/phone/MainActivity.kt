package com.remote.swim.phone

import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.SpannableStringBuilder
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Wearable
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.MAX_POOL
import com.remote.swim.core.MIN_POOL
import com.remote.swim.core.Programs
import com.remote.swim.core.Stats
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.Sync
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.WorkoutText
import com.remote.swim.core.Zone
import com.remote.swim.core.cssPace
import com.remote.swim.core.fitTo
import com.remote.swim.core.formatTime
import com.remote.swim.core.parseTime
import com.remote.swim.core.planPace
import com.remote.swim.phone.databinding.ActivityMainBinding
import com.remote.swim.phone.databinding.DialogCssBinding
import com.remote.swim.phone.databinding.DialogPasteBinding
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
            R.id.halfHour to Programs.HALF_HOUR,
            R.id.speed to Programs.SPEED,
            R.id.openWater to Programs.OPEN_WATER,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)

        ui.title.paintTitle()
        ui.send.paint(Tone.EASY)
        ui.zones.text = SpannableStringBuilder().apply {
            Zone.entries.forEach { dot(it).append("${it.title}     ") }
        }
        ui.send.setOnClickListener { send() }
        ui.history.setOnClickListener { startActivity(Intent(this, HistoryActivity::class.java)) }
        ui.goalEdit.setOnClickListener { askGoal() }
        ui.screenOn.isChecked = store.keepScreenOn
        ui.screenOn.setOnCheckedChangeListener { _, on ->
            store.keepScreenOn = on
            applyScreenOn(store)
        }
        ui.cssEdit.setOnClickListener { askCss() }
        ui.addWorkout.setOnClickListener { edit(-1) }
        ui.paste.paint(Tone.ENDURANCE)
        ui.paste.setOnClickListener { askProgram(copiedProgram()) }
        ui.pool25.setOnClickListener { update { it.copy(pool = 25) } }
        ui.pool50.setOnClickListener { update { it.copy(pool = 50) } }
        ui.poolOther.setOnClickListener { askPool() }
        levels.forEach { (id, workouts) ->
            findViewById<View>(id).setOnClickListener { chooseLevel(workouts) }
        }
        if (savedInstanceState == null && intent.action == Intent.ACTION_SEND) {
            askProgram(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
        }
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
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

    private fun askGoal() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            if (store.weekGoal > 0) setText(store.weekGoal.toString())
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("شحال من متر بغيتي فالأسبوع؟")
            .setMessage("خليها خاوية إلا ما بغيتيش هدف")
            .setView(input)
            .setPositiveButton("سجّل") { _, _ ->
                store.weekGoal = (input.text.toString().toIntOrNull() ?: 0).coerceIn(0, MAX_WEEK_GOAL)
                renderWeek()
            }
            .setNegativeButton("لا", null)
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

    /** What the user copied last, but only if it is a workout. */
    private fun copiedProgram(): String {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return ""
        val text = if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(this).toString() else ""
        return if (WorkoutText.parse(text) != null) text else ""
    }

    private fun askProgram(text: String) {
        val input = DialogPasteBinding.inflate(layoutInflater)
        input.program.setText(text)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("برنامج مكتوب")
            .setView(input.root)
            .setPositiveButton("حولو لنص ساعة", null)
            .setNegativeButton("خليه كامل", null)
            .setNeutralButton("لا", null)
            .show()
        fun open(change: (Workout) -> Workout) {
            // The dialog stays open with the text when nothing could be read.
            val parsed = WorkoutText.parse(input.program.text.toString())
                ?: return toast("ما لقيت حتى تمرين. كتبو بحال: 4×50 م حرة، راحة 20 ث")
            dialog.dismiss()
            startActivity(
                Intent(this, EditActivity::class.java)
                    .putExtra(EditActivity.EXTRA_WORKOUT, change(parsed.workout).toJson().toString())
                    .putExtra(EditActivity.EXTRA_GUESSED, parsed.guessedRest)
            )
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            open { it.fitTo(HALF_HOUR_SEC, planPace(store.plan.cssSec)) }
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { open { it } }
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
        ui.levelGroup.clearCheck()
        levels.entries.firstOrNull { it.value == plan.workouts }?.let { ui.levelGroup.check(it.key) }
        ui.css.text =
            if (plan.cssSec > 0) "${formatTime(plan.cssSec * 1000L)} لكل 100م. الساعة كتوريك الوقت المستهدف."
            else "مازال ما درتي الاختبار. بلا بيه الساعة ما كتوريش وقت مستهدف."

        ui.workouts.removeAllViews()
        plan.workouts.forEachIndexed { i, w ->
            val card = RowCardBinding.inflate(layoutInflater, ui.workouts, true)
            card.title.text = "${w.name} · ${w.totalDistance(plan.pool)} م"
            card.subtitle.text = w.focus
            card.top.background = Tone.of(w).cardTop(resources.displayMetrics.density)
            card.title.setTextColor(Tone.INK)
            card.subtitle.setTextColor(Tone.INK)
            card.detail.setPadding(card.detail.paddingLeft, card.top.paddingTop, card.detail.paddingRight, card.detail.paddingBottom)
            card.detail.text = SpannableStringBuilder().apply {
                w.sets.forEachIndexed { n, s ->
                    if (n > 0) append("\n")
                    dot(s.zone).append("${s.reps} × ${s.distance}م ${s.label}")
                    if (s.zone != Zone.EASY) append(" · ${s.zone.title}")
                    if (s.restSec > 0) append(" · ").colored("راحة ${s.restSec}ث", Tone.REST.text)
                }
            }
            card.root.setOnClickListener { edit(i) }
        }
        renderWeek()
    }

    private fun renderWeek() {
        val done = Stats.weeks(store.results(), System.currentTimeMillis(), 1).single()
        val goal = store.weekGoal
        ui.weekDistance.text = "$done م"
        ui.weekDetail.text = when {
            goal == 0 -> "هاد الأسبوع · ورك باش تشوف النتائج"
            done >= goal -> "وصلتي لهدف الأسبوع ($goal م). تبارك الله"
            else -> "باقي ${goal - done} م لهدف الأسبوع ($goal م)"
        }
        ui.weekProgress.visibility = if (goal > 0) View.VISIBLE else View.GONE
        ui.weekProgress.max = goal.coerceAtLeast(1)
        ui.weekProgress.progress = done.coerceAtMost(goal)
        ui.weekProgress.setIndicatorColor((if (done >= goal) Tone.ENDURANCE else Tone.EASY).text)
        ui.goalEdit.text = if (goal > 0) "بدل هدف الأسبوع" else "حدد هدف الأسبوع"
    }

    private fun edit(index: Int) =
        startActivity(Intent(this, EditActivity::class.java).putExtra(EditActivity.EXTRA_INDEX, index))

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        const val HALF_HOUR_SEC = 30 * 60
        private const val MAX_WEEK_GOAL = 100_000
    }
}
