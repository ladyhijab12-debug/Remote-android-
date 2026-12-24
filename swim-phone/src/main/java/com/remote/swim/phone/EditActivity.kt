package com.remote.swim.phone

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone
import com.remote.swim.core.estimateSec
import com.remote.swim.core.fitTo
import com.remote.swim.core.planPace
import com.remote.swim.phone.databinding.ActivityEditBinding
import com.remote.swim.phone.databinding.RowSetBinding

/** Edits one workout, or creates one, empty or from [EXTRA_WORKOUT], when no index is given. */
class EditActivity : AppCompatActivity() {
    private class Row(val ui: RowSetBinding, var zone: Zone)

    private lateinit var ui: ActivityEditBinding
    private lateinit var store: Store
    private val rows = mutableListOf<Row>()
    private val index by lazy { intent.getIntExtra(EXTRA_INDEX, -1) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityEditBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        applyScreenOn(store)
        ui.title.paintTitle()
        ui.save.paint(Tone.EASY)

        val workout = (savedInstanceState?.getString(STATE) ?: intent.getStringExtra(EXTRA_WORKOUT))
            ?.let { Workout.fromJson(org.json.JSONObject(it)) }
            ?: store.plan.workouts.getOrNull(index)
            ?: Workout("حصة جديدة", "", listOf(NEW_SET))
        ui.name.setText(workout.name)
        ui.focus.setText(workout.focus)
        workout.sets.forEach(::addRow)
        updateTotal()
        if (intent.getBooleanExtra(EXTRA_GUESSED, false)) ui.note.visibility = View.VISIBLE

        ui.halfHour.paint(Tone.ENDURANCE)
        ui.halfHour.setOnClickListener { fitHalfHour() }
        ui.addSet.setOnClickListener {
            addRow(NEW_SET)
            updateTotal()
        }
        ui.save.setOnClickListener { save() }
        ui.delete.setOnClickListener { confirmDelete() }
        ui.delete.visibility = if (index >= 0) View.VISIBLE else View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val sets = rows.map { read(it) ?: NEW_SET }
        outState.putString(STATE, Workout(ui.name.text.toString(), ui.focus.text.toString(), sets).toJson().toString())
    }

    private fun addRow(set: SwimSet) {
        val row = Row(RowSetBinding.inflate(layoutInflater, ui.sets, true), set.zone)
        rows += row
        with(row.ui) {
            // Every row has the same view ids, so the automatic state restore would mix them up.
            listOf(label, reps, distance, rest).forEach { it.isSaveEnabled = false }
            label.setText(set.label)
            reps.setText(set.reps.toString())
            distance.setText(set.distance.toString())
            rest.setText(set.restSec.toString())
            listOf(reps, distance, rest).forEach { it.doAfterTextChanged { updateTotal() } }
            zone.show(set.zone)
            zone.setOnClickListener {
                MaterialAlertDialogBuilder(this@EditActivity)
                    .setTitle("الشدة")
                    .setItems(Zone.entries.map { SpannableStringBuilder().dot(it).append(it.title) }.toTypedArray<CharSequence>()) { _, i ->
                        row.zone = Zone.entries[i]
                        zone.show(row.zone)
                    }.show()
            }
            up.setOnClickListener {
                val i = rows.indexOf(row)
                if (i > 0) {
                    rows.removeAt(i)
                    rows.add(i - 1, row)
                    ui.sets.removeView(root)
                    ui.sets.addView(root, i - 1)
                }
            }
            remove.setOnClickListener {
                rows.remove(row)
                ui.sets.removeView(root)
                updateTotal()
            }
        }
    }

    private fun MaterialButton.show(zone: Zone) {
        text = "الشدة: ${zone.title}"
        paint(Tone.of(zone))
    }

    private fun fitHalfHour() {
        val sets = rows.map(::read)
        if (sets.isEmpty() || null in sets) return askNumbers()
        val half = Workout("", "", sets.filterNotNull()).fitTo(MainActivity.HALF_HOUR_SEC, planPace(store.plan.cssSec))
        rows.clear()
        ui.sets.removeAllViews()
        half.sets.forEach(::addRow)
        updateTotal()
    }

    private fun askNumbers() = Toast.makeText(this, "عمر التكرار والمسافة فكل مجموعة", Toast.LENGTH_LONG).show()

    /** Null when a number is missing or out of range. */
    private fun read(row: Row): SwimSet? {
        val reps = row.ui.reps.text.toString().toIntOrNull()?.takeIf { it in 1..100 } ?: return null
        val distance = row.ui.distance.text.toString().toIntOrNull()?.takeIf { it in 1..10_000 } ?: return null
        val rest = (row.ui.rest.text.toString().ifBlank { "0" }).toIntOrNull()?.takeIf { it in 0..3600 } ?: return null
        return SwimSet(row.ui.label.text.toString().trim().ifEmpty { "سباحة" }, reps, distance, rest, row.zone)
    }

    private fun updateTotal() {
        val workout = Workout("", "", rows.mapNotNull(::read))
        val seconds = workout.estimateSec(planPace(store.plan.cssSec))
        ui.total.text = "المجموع: ${workout.totalDistance(store.plan.pool)} م · تقريبا ${(seconds + 30) / 60} دقيقة"
        ui.halfHour.visibility = if (seconds > MainActivity.HALF_HOUR_SEC) View.VISIBLE else View.GONE
    }

    private fun save() {
        val sets = rows.map(::read)
        if (sets.isEmpty() || null in sets) return askNumbers()
        val workout = Workout(
            ui.name.text.toString().trim().ifEmpty { "حصة" }, ui.focus.text.toString().trim(), sets.filterNotNull(),
        )
        val plan = store.plan
        val workouts = plan.workouts.toMutableList()
        if (index in workouts.indices) workouts[index] = workout else workouts += workout
        store.plan = plan.copy(workouts = workouts)
        Toast.makeText(this, "تسجلات. ما تنساش تصيفطها للساعة", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setMessage("نمسح هاد الحصة من البرنامج؟")
            .setPositiveButton("مسح") { _, _ ->
                val plan = store.plan
                store.plan = plan.copy(workouts = plan.workouts.filterIndexed { i, _ -> i != index })
                finish()
            }
            .setNegativeButton("لا", null)
            .show()
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val EXTRA_WORKOUT = "new"
        const val EXTRA_GUESSED = "guessed"
        private const val STATE = "workout"
        private val NEW_SET = SwimSet("سباحة حرة", 4, 50, 20)
    }
}
