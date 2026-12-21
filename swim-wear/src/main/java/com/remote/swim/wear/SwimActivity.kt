package com.remote.swim.wear

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import com.remote.swim.core.Step
import com.remote.swim.core.SwimEngine
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Workout
import com.remote.swim.core.formatTime
import com.remote.swim.wear.databinding.ActivitySwimBinding

/**
 * Ready screen, live screen and summary. In the water the screen ignores taps:
 * the back button is the control, and only a long press opens the menu.
 */
class SwimActivity : Activity() {
    private lateinit var ui: ActivitySwimBinding
    private lateinit var plan: SwimPlan
    private lateinit var workout: Workout
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 200)
        }
    }
    private val hideMenu = Runnable { ui.menu.visibility = View.GONE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivitySwimBinding.inflate(layoutInflater)
        setContentView(ui.root)
        // With the screen off the watch delivers lengths minutes late, too late for the rest timer.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        plan = Store(this).plan
        workout = plan.workouts.getOrNull(intent.getIntExtra(EXTRA_INDEX, FREE)) ?: Workout.FREE

        ui.live.setOnClickListener { if (SwimService.engine == null) onButton() }
        ui.live.setOnLongClickListener {
            if (SwimService.engine != null) showMenu()
            true
        }
        ui.menuBack.setOnClickListener { hideMenu.run() }
        ui.menuPause.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            SwimService.engine?.let { if (it.isPaused) it.resume(now) else it.pause(now) }
            hideMenu.run()
        }
        ui.menuUndo.setOnClickListener {
            SwimService.engine?.undo()
            hideMenu.run()
        }
        ui.menuFinish.setOnClickListener {
            SwimService.engine?.finish(SystemClock.elapsedRealtime())
            hideMenu.run()
        }
    }

    override fun onStart() {
        super.onStart()
        handler.post(refresh)
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        super.onStop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_STEM_1) return super.onKeyDown(keyCode, event)
        if (event.repeatCount > 0) return true
        val e = SwimService.engine
        when {
            ui.menu.visibility == View.VISIBLE -> hideMenu.run()
            // Before the start and after the end the back button means "back".
            e == null -> if (keyCode == KeyEvent.KEYCODE_BACK) finish() else onButton()
            e.isPaused -> e.resume(SystemClock.elapsedRealtime())
            else -> e.press(SystemClock.elapsedRealtime())
        }
        render()
        return true
    }

    private fun onButton() {
        if (SwimService.lastResult != null) finish()
        else SwimService.start(this, workout, plan.pool, plan.cssSec)
        render()
    }

    override fun finish() {
        SwimService.clearResult()
        super.finish()
    }

    private fun showMenu() {
        val e = SwimService.engine ?: return
        ui.menuPause.text = if (e.isPaused) "كمّل" else "وقفة"
        ui.menuUndo.visibility = if (e.canUndo) View.VISIBLE else View.GONE
        ui.menu.scrollTo(0, 0)
        ui.menu.visibility = View.VISIBLE
        handler.removeCallbacks(hideMenu)
        handler.postDelayed(hideMenu, 8000)
    }

    private fun render() {
        val e = SwimService.engine
        val result = SwimService.lastResult
        when {
            e != null -> renderLive(e)
            result != null -> renderSummary(result)
            else -> show(
                workout.name, "ابدا", if (workout.isFree) "مسبح ${plan.pool} م" else "${workout.totalDistance(plan.pool)} م",
                workout.focus, "قيس الشاشة باش تبدا",
            )
        }
    }

    private fun renderLive(e: SwimEngine) {
        val now = SystemClock.elapsedRealtime()
        val totals = buildString {
            append("${e.distance} م · ${formatTime(e.totalElapsed(now))}")
            if (e.heartRate > 0) append(" · ♥ ${e.heartRate}")
        }
        val source = when (SwimService.sensors) {
            SwimService.Sensors.STARTING -> "كنشعلو الحساسات…"
            SwimService.Sensors.AUTO -> null
            SwimService.Sensors.MANUAL -> "الحساب بالزر فقط"
            SwimService.Sensors.LOST -> "الحساس وقف، كمّل بالزر"
        }
        when (val s = e.step) {
            is Step.Swim -> {
                val title = if (s.reps > 1 && s.targetLengths > 0) "${s.rep}/${s.reps} ${s.label}" else s.label
                val lengths = if (s.targetLengths > 0) "الطول ${e.lengths} من ${s.targetLengths}" else "${e.lengths} طول"
                val target = if (s.targetMs > 0) "\nالهدف ${formatTime(s.targetMs)}" else ""
                show(title, formatTime(e.stepElapsed(now)), lengths + target, totals, source ?: "الزر: وصلت")
            }
            is Step.Rest -> {
                val time = if (s.durationMs > 0) e.restLeft(now) + 999 else e.stepElapsed(now)
                val next = e.nextSwim?.let { n ->
                    if (n.targetLengths > 0) "الجاي: ${n.label} ${n.targetLengths * plan.pool} م" else ""
                }.orEmpty()
                show("راحة", formatTime(time), next, totals, "الزر: نطلق دابا", rest = true)
            }
        }
        if (e.isPaused) ui.title.text = "موقوفة"
        if (e.isPaused) ui.hint.text = "الزر: كمّل"
    }

    private fun renderSummary(r: SwimResult) = show(
        "تبارك الله عليك",
        "${r.distance} م",
        "${formatTime(r.durationMs)} · ${formatTime(r.paceMsPer100)} لكل 100م",
        if (r.avgHr > 0) "♥ متوسط ${r.avgHr} · أقصى ${r.maxHr}" else "",
        if (r.distance > 0) "النتيجة غادية للتليفون" else "ما تحسب حتى طول، ما تسجل والو",
    )

    private fun show(title: String, big: String, line1: String, line2: String, hint: String, rest: Boolean = false) {
        val color = getColor(if (rest) R.color.rest else R.color.brand)
        ui.title.text = title
        ui.title.setTextColor(color)
        ui.big.text = big
        ui.big.setTextColor(if (rest) color else getColor(R.color.text))
        ui.line1.text = line1
        ui.line2.text = line2
        ui.hint.text = hint
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val FREE = -1
    }
}
