package com.remote.swim.phone

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Drill
import com.remote.swim.core.Drills
import com.remote.swim.core.Move
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Workout
import com.remote.swim.core.with
import com.remote.swim.phone.databinding.ActivityDrillsBinding
import com.remote.swim.phone.databinding.RowDrillBinding

/** Exercises by the problem that they solve; each can go into a workout. */
class DrillsActivity : AppCompatActivity() {
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = ActivityDrillsBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        ui.title.paintTitle()
        for ((problem, drills) in Drills.GROUPS) {
            ui.list.addSection(problem)
            for (drill in drills) with(RowDrillBinding.inflate(layoutInflater, ui.list, true)) {
                name.text = drill.name
                how.text = drill.how
                feel.text = "ركز على: ${drill.feel}"
                watch.setOnClickListener { startActivity(SessionActivity.intent(this@DrillsActivity, Move.of(drill.set), drill.name)) }
                add.setOnClickListener { choose(drill) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
    }

    private fun choose(drill: Drill) {
        val workouts = store.plan.workouts
        MaterialAlertDialogBuilder(this)
            .setTitle("فأي حصة؟")
            .setItems((workouts.map { it.name } + "حصة جديدة").toTypedArray()) { _, i ->
                val workout = workouts.getOrNull(i)
                when {
                    workout == null -> startActivity(
                        Intent(this, EditActivity::class.java).putExtra(EditActivity.EXTRA_WORKOUT, start(drill).toJson().toString())
                    )
                    drill.set in workout.sets -> toast("هاد التمرين ديجا فـ «${workout.name}»")
                    else -> {
                        store.plan = store.plan.let { p ->
                            p.copy(workouts = p.workouts.mapIndexed { n, w -> if (n == i) w.with(drill) else w })
                        }
                        store.sendPlan {}
                        toast("تزاد فـ «${workout.name}»، وكيوصل للساعة بوحدو")
                    }
                }
            }
            .show()
    }

    private fun start(drill: Drill) = Workout(
        "تقنية: ${drill.name}", drill.feel,
        listOf(SwimSet("إحماء ساهل", 1, 200, 30), SwimSet("سباحة حرة", 6, 50, 20), SwimSet("تهدئة", 1, 100, 0)),
    ).with(drill)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
