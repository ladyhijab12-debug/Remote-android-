package com.remote.swim.wear

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.ContextThemeWrapper
import android.view.ViewGroup.MarginLayoutParams
import android.widget.LinearLayout
import android.view.WindowManager
import android.widget.TextView
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
import com.remote.swim.wear.databinding.ActivityMainBinding

/** Lists the workouts; a tap opens one. */
class MainActivity : Activity() {
    private lateinit var ui: ActivityMainBinding
    private lateinit var store: Store

    /** The phone may send another plan while the list is on the screen. */
    private val storeChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> render() }

    private val screenMayRest = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        store = Store(this)
        if (SwimService.engine == null) store.sendCheckpoint()

        ui.pool.setOnClickListener {
            val plan = store.plan
            store.plan = plan.copy(pool = if (plan.pool == 25) 50 else 25)
        }
        ui.title.paint.shader =
            LinearGradient(0f, 0f, ui.title.paint.measureText(ui.title.text.toString()), 0f, Tone.TITLE, null, Shader.TileMode.CLAMP)
        ui.pool.setTextColor(Tone.EASY.text)
        ui.lock.setOnClickListener { store.swimLock = !store.swimLock }
        askPermissions()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (SwimService.engine != null) {
            startActivity(Intent(this, SwimActivity::class.java))
            return
        }
        render()
        store.listen(storeChanged)
        store.fetchPlan()
        ui.scroll.requestFocus()
        // Long enough to choose a workout with wet hands, short enough for the battery.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ui.root.postDelayed(screenMayRest, SwimActivity.IDLE_SCREEN_MS)
    }

    override fun onPause() {
        ui.root.removeCallbacks(screenMayRest)
        screenMayRest.run()
        store.unlisten(storeChanged)
        super.onPause()
    }

    private fun render() {
        val plan = store.plan
        ui.workouts.removeAllViews()
        plan.workouts.forEach { addButton(it, "${it.totalDistance(plan.pool)} م") }
        addButton(Workout.FREE, "بلا حدود")
        ui.pool.text = "المسبح: ${plan.pool} م"
        ui.lock.text = if (store.swimLock) "قفل السباحة: شاعل" else "قفل السباحة: طافي"
        ui.lock.setTextColor(getColor(if (store.swimLock) R.color.ahead else R.color.text_dim))
        ui.status.text = when {
            // Without the workout notification the watch may still go back to the watch face.
            missingPermissions().isNotEmpty() -> "وافق على الأذونات كاملين من الإعدادات، باش الشاشة تبقى والأطوال يتحسبو"
            store.hasPhonePlan -> "البرنامج جا من التليفون"
            else -> "البرنامج الأصلي"
        }
    }

    private fun addButton(workout: Workout, detail: String) {
        val button = TextView(ContextThemeWrapper(this, R.style.WatchButton), null, 0, R.style.WatchButton)
        button.text = SpannableStringBuilder()
            .append(workout.name, StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            .append("\n$detail", RelativeSizeSpan(0.85f), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        button.background = Tone.of(workout).button(this)
        button.setTextColor(Tone.INK)
        button.setOnClickListener {
            startActivity(Intent(this, SwimActivity::class.java).putExtra(SwimActivity.EXTRA_WORKOUT, workout.toJson().toString()))
        }
        val params = LinearLayout.LayoutParams(MarginLayoutParams.MATCH_PARENT, MarginLayoutParams.WRAP_CONTENT)
        params.topMargin = (6 * resources.displayMetrics.density).toInt()
        ui.workouts.addView(button, params)
    }

    private fun missingPermissions(): List<String> {
        val wanted = mutableListOf(Manifest.permission.BODY_SENSORS, Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        return wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }

    private fun askPermissions() {
        val missing = missingPermissions()
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }
}
