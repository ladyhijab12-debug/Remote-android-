package com.remote.swim.wear

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.wear.ambient.AmbientLifecycleObserver
import com.remote.swim.core.RepResult
import com.remote.swim.core.Step
import com.remote.swim.core.SwimEngine
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.core.formatTime
import com.remote.swim.wear.databinding.ActivitySwimBinding
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Ready screen, live screen and summary.
 *
 * During a workout the button is the control: once for "arrived" or "go", twice for the menu.
 * Galaxy watches report no long presses of a button, so repeated presses have to do. Touches are ignored
 * because water makes them too; only a finger that rests on one spot opens the menu.
 * A paused workout is not locked: it shows the menu until the swimmer goes on or ends it.
 */
class SwimActivity : ComponentActivity() {
    private lateinit var ui: ActivitySwimBinding
    private lateinit var plan: SwimPlan
    private lateinit var workout: Workout
    private val store by lazy { Store(this) }
    private val handler = Handler(Looper.getMainLooper())
    private var ambient = false

    /** When the ready screen or the summary appeared; they may switch off after a while. */
    private var idleSince = 0L

    private var presses = 0
    private var firstPress = 0L
    private val settlePresses = Runnable {
        val count = presses
        presses = 0
        if (count >= MENU_PRESSES) showMenu() else if (count > 0) onSinglePress(firstPress)
    }

    private var holdX = 0f
    private var holdY = 0f
    private val holdDone = Runnable {
        ui.ring.stopHold()
        showMenu()
    }

    /** Until then a touch gets the answer how to reach the menu. */
    private var explainUntil = 0L
    private var menuSince = 0L
    private val hideMenu = Runnable { closeMenu() }
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, if (ambient) 1000 else 200)
        }
    }

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) = setAmbient(true)
        override fun onUpdateAmbient() = render()
        override fun onExitAmbient() = setAmbient(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivitySwimBinding.inflate(layoutInflater)
        setContentView(ui.root)
        // Being an always-on app keeps the workout visible even if the watch dims the screen.
        if (packageManager.systemSharedLibraryNames.orEmpty().contains(WEAR_LIBRARY)) {
            lifecycle.addObserver(AmbientLifecycleObserver(this, ambientCallback))
        }

        plan = store.plan
        val index = intent.getIntExtra(EXTRA_INDEX, FREE)
        workout = plan.workouts.getOrNull(index) ?: if (index == HALF_HOUR) Workout.HALF_HOUR else Workout.FREE

        ui.live.setOnClickListener { onTap() }
        ui.menuBack.setOnClickListener { closeMenu() }
        ui.menuPause.setOnClickListener {
            val e = SwimService.engine
            if (e?.isPaused == false) {
                e.pause(SystemClock.elapsedRealtime())
                showMenu()
            } else {
                goOn()
            }
        }
        ui.menuUndo.setOnClickListener {
            SwimService.engine?.undo()
            goOn()
        }
        ui.menuLock.setOnClickListener {
            store.swimLock = !store.swimLock
            showMenu()
        }
        ui.menuFinish.setOnClickListener {
            if (ui.menuFinish.text == FINISH) {
                ui.menuFinish.text = FINISH_SURE
                ui.menuFinish.icon(0)
                closeMenuLater()
            } else {
                SwimService.engine?.finish(SystemClock.elapsedRealtime())
                closeMenu()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        SwimService.screenVisible = true
        idleSince = SystemClock.elapsedRealtime()
        handler.post(refresh)
        if (SwimService.engine?.isPaused == true) showMenu()
    }

    override fun onStop() {
        SwimService.screenVisible = false
        handler.removeCallbacksAndMessages(null)
        if (presses > 0) settlePresses.run()
        ui.ring.stopHold()
        closeMenu()
        super.onStop()
    }

    private fun setAmbient(value: Boolean) {
        ambient = value
        render()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode !in BUTTONS) return super.onKeyDown(keyCode, event)
        if (event.repeatCount > 0) return true
        when {
            // One press too many must not close the menu that the presses just opened.
            ui.menu.visibility == View.VISIBLE ->
                if (SystemClock.elapsedRealtime() - menuSince > PRESS_GAP_MS) goOn()
            // Before the start and after the end the back button means "back".
            SwimService.engine == null -> if (keyCode == KeyEvent.KEYCODE_BACK) finish() else onTap()
            else -> countPress()
        }
        render()
        return true
    }

    /** Waits for more presses, but remembers when the first one happened so that no time is lost. */
    private fun countPress() {
        if (presses == 0) firstPress = SystemClock.elapsedRealtime()
        presses++
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        handler.removeCallbacks(settlePresses)
        if (presses >= MENU_PRESSES) settlePresses.run() else handler.postDelayed(settlePresses, PRESS_GAP_MS)
    }

    private fun onSinglePress(at: Long) {
        SwimService.engine?.press(at)
        render()
    }

    /** During a workout touches never reach the views, except in the menu. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (SwimService.engine == null || ui.menu.visibility == View.VISIBLE) return super.dispatchTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                holdX = event.x
                holdY = event.y
                val hold = if (store.swimLock) LOCKED_HOLD_MS else HOLD_MS
                handler.postDelayed(holdDone, hold)
                ui.ring.startHold(hold)
                explainUntil = SystemClock.elapsedRealtime() + EXPLAIN_MS
                render()
            }
            MotionEvent.ACTION_MOVE ->
                if (hypot(event.x - holdX, event.y - holdY) > HOLD_SLOP_DP * resources.displayMetrics.density) stopHold()
            else -> stopHold()
        }
        return true
    }

    private fun stopHold() {
        handler.removeCallbacks(holdDone)
        ui.ring.stopHold()
    }

    private fun onTap() {
        if (SwimService.engine != null) return
        if (SwimService.lastResult == null) SwimService.start(this, workout, plan.pool, plan.cssSec)
        // Water must not wipe the summary away before it was read.
        else if (SystemClock.elapsedRealtime() - idleSince > SUMMARY_MIN_MS) finish()
        render()
    }

    override fun finish() {
        SwimService.clearResult()
        super.finish()
    }

    private fun showMenu() {
        val e = SwimService.engine ?: return
        val done = "${e.distance} م · ${formatTime(e.totalElapsed(SystemClock.elapsedRealtime()))}"
        ui.menuTitle.text = if (e.isPaused) "موقوفة\n$done" else done
        ui.menuPause.text = if (e.isPaused) "كمّل" else "وقفة"
        ui.menuPause.background = (if (e.isPaused) Tone.ENDURANCE else Tone.THRESHOLD).button(this)
        ui.menuPause.icon(if (e.isPaused) R.drawable.ic_play else R.drawable.ic_pause)
        ui.menuFinish.background = Tone.STOP.button(this)
        ui.menuFinish.icon(R.drawable.ic_stop)
        ui.menuBack.visibility = if (e.isPaused) View.GONE else View.VISIBLE
        ui.menuUndo.visibility = if (e.canUndo) View.VISIBLE else View.GONE
        ui.menuLock.text = if (store.swimLock) "حيد القفل" else "شعل القفل"
        ui.menuFinish.text = FINISH
        ui.menu.scrollTo(0, 0)
        if (ui.menu.visibility != View.VISIBLE) menuSince = SystemClock.elapsedRealtime()
        ui.menu.visibility = View.VISIBLE
        render()
        closeMenuLater()
    }

    private fun TextView.icon(id: Int) = setCompoundDrawablesWithIntrinsicBounds(0, id, 0, 0)

    private fun closeMenuLater() {
        handler.removeCallbacks(hideMenu)
        if (SwimService.engine?.isPaused == false) handler.postDelayed(hideMenu, MENU_MS)
    }

    private fun closeMenu() {
        handler.removeCallbacks(hideMenu)
        ui.menu.visibility = View.GONE
    }

    private fun goOn() {
        SwimService.engine?.resume(SystemClock.elapsedRealtime())
        closeMenu()
    }

    private fun render() {
        val e = SwimService.engine
        val result = SwimService.lastResult
        val now = SystemClock.elapsedRealtime()
        if (e == null) closeMenu()
        if (e?.isPaused == false) idleSince = now
        // With the screen off the watch delivers lengths minutes late, too late for the rest timer.
        if (now - idleSince < IDLE_SCREEN_MS) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        when {
            e != null -> renderLive(e, now)
            result != null -> renderSummary(result)
            else -> {
                val tone = Tone.of(workout)
                show(
                    workout.name, "ابدا", if (workout.isFree) "مسبح ${plan.pool} م" else "${workout.totalDistance(plan.pool)} م",
                    workout.focus, "قيس الشاشة باش تبدا\nباش توقف: الزر مرتين", tone, 1f, button = true,
                )
            }
        }
    }

    private fun renderLive(e: SwimEngine, now: Long) {
        val totals = SpannableStringBuilder().colored("${e.distance} م", R.color.distance).append(" · ")
            .colored(formatTime(e.totalElapsed(now)), R.color.time)
        if (e.heartRate > 0) totals.append(" · ").colored("♥ ${e.heartRate}", R.color.heart)
        val source = when (SwimService.sensors) {
            SwimService.Sensors.STARTING -> "كنشعلو الحساسات…"
            SwimService.Sensors.AUTO -> null
            SwimService.Sensors.MANUAL -> "احسب بالزر · مرتين: توقف"
            SwimService.Sensors.LOST -> "الحساس وقف، كمّل بالزر"
        }
        when (val s = e.step) {
            is Step.Swim -> {
                val title = if (s.reps > 1 && s.targetLengths > 0) "${s.rep}/${s.reps} ${s.label}" else s.label
                val line = SpannableStringBuilder(
                    if (s.targetLengths > 0) "الطول ${e.lengths} من ${s.targetLengths}" else "${e.lengths} طول"
                )
                if (s.targetMs > 0) line.append("\nالهدف ${formatTime(s.targetMs)}").pace(e.behindTargetMs)
                else if (e.goalMs > 0) line.append("\nالهدف ${formatTime(e.goalMs)}")
                val done = when {
                    s.targetLengths > 0 -> e.lengths.toFloat() / s.targetLengths
                    e.goalMs > 0 -> e.totalElapsed(now).toFloat() / e.goalMs
                    else -> e.distance % 100 / 100f
                }
                show(
                    title, formatTime(e.stepElapsed(now)), line, totals, source ?: "الزر: وصلت · مرتين: توقف",
                    if (workout.goalSec > 0) Tone.of(workout) else Tone.of(s.zone), done,
                )
            }
            is Step.Rest -> {
                val time = if (s.durationMs > 0) e.restLeft(now) + 999 else e.stepElapsed(now)
                val next = e.nextSwim?.let { n ->
                    if (n.targetLengths > 0) "الجاي: ${n.label} ${n.targetLengths * plan.pool} م" else ""
                }.orEmpty()
                show(
                    if (e.isCountdown) "وجد راسك" else "راحة", formatTime(time), next,
                    e.lastRep?.let(::describe) ?: "", "مرتين: توقف",
                    Tone.REST, if (s.durationMs > 0) e.restLeft(now).toFloat() / s.durationMs else 1f,
                )
            }
        }
        if (now < explainUntil) ui.hint.text = "خلي صبعك ثابت"
    }

    private fun SpannableStringBuilder.colored(text: String, color: Int) =
        append(text, ForegroundColorSpan(getColor(color)), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    private fun SpannableStringBuilder.pace(behindMs: Long?) {
        val seconds = (behindMs ?: return) / 1000
        when {
            abs(seconds) < 1 -> colored(" · فالوقت", R.color.ahead)
            seconds > 0 -> colored(" · متأخر ${seconds}ث", R.color.behind)
            else -> colored(" · سابق ${-seconds}ث", R.color.ahead)
        }
    }

    private fun describe(r: RepResult) = buildString {
        append("آخر ${r.distance} م: ${formatTime(r.timeMs)}")
        append("\n${formatTime(r.paceMsPer100)} لكل 100م")
        r.swolf?.let { append(" · SWOLF $it") }
    }

    private fun renderSummary(r: SwimResult) = show(
        "تبارك الله عليك",
        "${r.distance} م",
        SpannableStringBuilder().colored(formatTime(r.durationMs), R.color.time)
            .append(" · ").colored("${formatTime(r.paceMsPer100)} لكل 100م", R.color.distance),
        SpannableStringBuilder().apply {
            if (r.avgHr > 0) colored("♥ متوسط ${r.avgHr} · أقصى ${r.maxHr}", R.color.heart)
        },
        if (r.distance > 0) "النتيجة غادية للتليفون" else "ما تحسب حتى طول، ما تسجل والو",
        Tone.DONE, 1f,
    )

    /** [button] draws the big word as something to tap. */
    private fun show(
        title: String, big: String, line1: CharSequence, line2: CharSequence, hint: String,
        tone: Tone, progress: Float, button: Boolean = false,
    ) {
        ui.ring.show(if (ambient || ui.menu.visibility == View.VISIBLE) null else tone, progress)
        ui.title.text = title
        ui.title.setTextColor(tone.text)
        ui.big.text = big
        ui.big.setTextColor(if (button) Tone.INK else if (tone == Tone.REST) tone.text else getColor(R.color.text))
        if (button != (ui.big.background != null)) {
            ui.big.background = if (button) tone.button(this) else null
            val density = resources.displayMetrics.density
            val side = if (button) (30 * density).toInt() else 0
            ui.big.setPadding(side, 0, side, if (button) (4 * density).toInt() else 0)
        }
        ui.line1.text = line1
        ui.line2.text = line2
        ui.hint.text = hint
        // The dimmed screen shows only what a swimmer needs.
        val details = if (ambient) View.INVISIBLE else View.VISIBLE
        ui.line2.visibility = details
        ui.hint.visibility = details
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val FREE = -1
        const val HALF_HOUR = -2
        const val LOCKED_HOLD_MS = 1500L
        private const val HOLD_MS = 600L
        private const val HOLD_SLOP_DP = 20
        private const val MENU_PRESSES = 2
        private const val PRESS_GAP_MS = 1000L
        private const val EXPLAIN_MS = 3000L
        private const val MENU_MS = 10_000L
        private const val SUMMARY_MIN_MS = 5000L
        const val IDLE_SCREEN_MS = 5 * 60_000L
        private const val WEAR_LIBRARY = "com.google.android.wearable"
        private const val FINISH = "سالي"
        private const val FINISH_SURE = "متأكد؟\nعاود ورك"
        private val BUTTONS = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_STEM_1, KeyEvent.KEYCODE_STEM_2, KeyEvent.KEYCODE_STEM_3,
        )
    }
}
