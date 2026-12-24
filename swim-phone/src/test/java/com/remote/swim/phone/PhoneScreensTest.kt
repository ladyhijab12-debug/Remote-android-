package com.remote.swim.phone

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.remote.swim.core.Programs
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Tone
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Drives the real phone screens; pictures land in build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h1500dp-xhdpi")
class PhoneScreensTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun saveResult(weeksAgo: Int = 0, reps: Int = 4) {
        val result = SwimResult(
            System.currentTimeMillis() - weeksAgo * 7 * 24 * 3600_000L, "2. تحمل", 25, 1_500_000, 128, 151,
            List(reps) { RepResult("حرة ثابتة", 100, 4, 118_000L + it * 1000, 40, 115_000) },
        )
        val dir = File(app.filesDir, "sessions").apply { mkdirs() }
        File(dir, "${result.id}.json").writeText(result.toJson().toString())
    }

    @Test fun mainScreen() {
        saveResult()
        Store(app).plan = SwimPlan.DEFAULT.copy(cssSec = 105)
        Store(app).weekGoal = 3000
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(3, a.findViewById<ViewGroup>(R.id.workouts).childCount)
        assertEquals("400 م", a.findViewById<TextView>(R.id.weekDistance).text.toString())
        assertTrue(a.findViewById<TextView>(R.id.weekDetail).text.contains("2600"))
        a.shoot("phone-main")
        val rest = (a.findViewById<TextView>(R.id.detail).text as Spanned).getSpans(0, 1, ForegroundColorSpan::class.java)
        assertEquals("the warm-up is easy", Tone.EASY.dot, rest.single().foregroundColor)
        val bar = a.findViewById<LinearProgressIndicator>(R.id.weekProgress)
        assertEquals(Tone.EASY.text, bar.indicatorColor.single())
        saveResult(reps = 30)
        Robolectric.buildActivity(MainActivity::class.java).setup().get().let {
            assertEquals("green when the goal is reached", Tone.ENDURANCE.text, it.findViewById<LinearProgressIndicator>(R.id.weekProgress).indicatorColor.single())
        }
        a.findViewById<View>(R.id.openWater).performClick()
        assertEquals(Programs.OPEN_WATER, Store(app).plan.workouts)
        a.findViewById<View>(R.id.advanced).performClick()
        assertEquals(Programs.ADVANCED, Store(app).plan.workouts)
        a.findViewById<View>(R.id.pool50).performClick()
        assertEquals(50, Store(app).plan.pool)
    }

    @Test fun screenStaysOnOnlyWhenWanted() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun on() = a.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        assertTrue(on())
        a.findViewById<View>(R.id.screenOn).performClick()
        assertFalse(on())
        assertFalse(Store(app).keepScreenOn)
    }

    @Test fun editAndSave() {
        val a = Robolectric.buildActivity(
            EditActivity::class.java, Intent().putExtra(EditActivity.EXTRA_INDEX, 0)
        ).setup().get()
        a.shoot("phone-edit")
        val sets = a.findViewById<ViewGroup>(R.id.sets)
        sets.getChildAt(0).findViewById<TextView>(R.id.distance).text = "300"
        assertTrue(a.findViewById<TextView>(R.id.total).text.contains("1100"))
        sets.getChildAt(1).findViewById<View>(R.id.up).performClick()
        a.findViewById<View>(R.id.save).performClick()
        val saved = Store(app).plan.workouts
        assertEquals(3, saved.size)
        assertEquals(listOf(50, 300), saved[0].sets.take(2).map { it.distance })
    }

    @Test fun invalidSetIsNotSaved() {
        val a = Robolectric.buildActivity(EditActivity::class.java).setup().get()
        a.findViewById<ViewGroup>(R.id.sets).getChildAt(0).findViewById<TextView>(R.id.distance).text = ""
        a.findViewById<View>(R.id.save).performClick()
        assertFalse(a.isFinishing)
        assertEquals(3, Store(app).plan.workouts.size)
    }

    @Test fun history() {
        saveResult()
        listOf(1 to 21, 2 to 16, 4 to 30, 5 to 12, 7 to 9).forEach { (weeks, reps) -> saveResult(weeks, reps) }
        Store(app).weekGoal = 2000
        val a = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        val list = a.findViewById<ViewGroup>(R.id.list)
        assertEquals(6, list.childCount)
        assertTrue(a.findViewById<TextView>(R.id.records).text.startsWith("100 م: 1:58"))
        a.shoot("phone-history")
        list.getChildAt(0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as AlertDialog
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val chooser = shadowOf(a).nextStartedActivity
        val sent = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertTrue(sent.getStringExtra(Intent.EXTRA_TEXT)!!.contains("400 م"))
    }

    @Test fun emptyHistoryShowsNoChart() {
        val a = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        assertEquals(View.GONE, a.findViewById<View>(R.id.charts).visibility)
    }

    @Test fun chartShowsTheTappedWeek() {
        saveResult(weeksAgo = 7)
        val a = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        a.shoot("phone-history-one")
        val chart = a.findViewById<WeekChartView>(R.id.weeks)
        assertEquals(7, chart.selected)
        chart.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, chart.width - 5f, 50f, 0))
        assertEquals("the oldest week is on the right", 0, chart.selected)
        a.shoot("phone-history-tapped")
    }

    private val coach = """
        Séance du jeudi :
        400 m en crawl rappel technique.
        4^50 m en battements de jambes sur le dos récup :10 s.
        8^50 m en dos normal avec planche .
        20 ^50 m en dos normale (objectif sortir plus haut le bras
        4*200 m en crawl normal recup :20 secondes.
    """.trimIndent()

    private fun dialog(): AlertDialog {
        shadowOf(Looper.getMainLooper()).idle()
        return org.robolectric.shadows.ShadowDialog.getLatestDialog() as AlertDialog
    }

    @Test fun copiedProgramBecomesHalfAnHourForTheWatch() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", coach))
        a.findViewById<View>(R.id.paste).performClick()
        val paste = dialog()
        assertEquals(coach, paste.findViewById<TextView>(R.id.program)!!.text.toString())
        paste.window!!.decorView.shoot("phone-paste")
        paste.getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        val edit = Robolectric.buildActivity(EditActivity::class.java, shadowOf(a).nextStartedActivity).setup().get()
        assertEquals("المجموع: 1150 م · تقريبا 29 دقيقة", edit.findViewById<TextView>(R.id.total).text.toString())
        assertEquals(View.VISIBLE, edit.findViewById<View>(R.id.note).visibility)
        edit.shoot("phone-half")
        edit.findViewById<View>(R.id.save).performClick()
        val saved = Store(app).plan.workouts
        assertEquals(4, saved.size)
        assertEquals("Séance du jeudi", saved.last().name)
    }

    @Test fun sharedProgramCanStayWholeAndBeShortenedLater() {
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, coach)
        val a = Robolectric.buildActivity(MainActivity::class.java, share).setup().get()
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        val edit = Robolectric.buildActivity(EditActivity::class.java, shadowOf(a).nextStartedActivity).setup().get()
        val total = edit.findViewById<TextView>(R.id.total)
        assertTrue(total.text.contains("2800 م"))
        edit.findViewById<View>(R.id.halfHour).performClick()
        assertTrue(total.text.contains("1150 م"))
        assertEquals(5, edit.findViewById<ViewGroup>(R.id.sets).childCount)
        assertEquals("nothing left to shorten", View.GONE, edit.findViewById<View>(R.id.halfHour).visibility)
    }

    @Test fun textWithoutExercisesKeepsTheDialogOpen() {
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "salut"))
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.findViewById<View>(R.id.paste).performClick()
        val paste = dialog()
        assertEquals("other copied text is left alone", "", paste.findViewById<TextView>(R.id.program)!!.text.toString())
        paste.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertTrue(paste.isShowing)
        assertNull(shadowOf(a).nextStartedActivity)
    }

    private fun Activity.shoot(name: String) = window.decorView.shoot(name)

    private fun View.shoot(name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        val v = this
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
