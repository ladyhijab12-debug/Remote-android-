package com.remote.swim.phone

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import com.remote.swim.core.Drills
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.Programs
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Tone
import com.remote.swim.core.Workout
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
        val rest = (a.findViewById<View>(R.id.workouts).findViewById<TextView>(R.id.detail).text as Spanned).getSpans(0, 1, ForegroundColorSpan::class.java)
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

    @Test fun copiedProgramStaysWholeAndGoesToTheWatch() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", coach))
        a.findViewById<View>(R.id.paste).performClick()
        val paste = dialog()
        assertEquals(coach, paste.findViewById<TextView>(R.id.program)!!.text.toString())
        paste.window!!.decorView.shoot("phone-paste")
        paste.getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        val edit = Robolectric.buildActivity(EditActivity::class.java, shadowOf(a).nextStartedActivity).setup().get()
        assertEquals("المجموع: 2800 م · تقريبا 72 دقيقة", edit.findViewById<TextView>(R.id.total).text.toString())
        assertEquals(View.VISIBLE, edit.findViewById<View>(R.id.note).visibility)
        edit.shoot("phone-program")
        edit.findViewById<View>(R.id.saveSend).performClick()
        assertTrue(edit.isFinishing)
        val sent = Store(app).watchPlan().workouts
        assertEquals(4, sent.size)
        assertEquals("Séance du jeudi", sent.last().name)
        assertEquals(2800, sent.last().metres)
    }

    @Test fun theSameProgramAgainAsksBeforeItTakesThePlaceOfTheOldOne() {
        val short = Workout("Séance du jeudi", "", listOf(SwimSet("crawl", 1, 200, 0)))
        Store(app).plan = SwimPlan.DEFAULT.copy(workouts = SwimPlan.DEFAULT.workouts + short)
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, coach)
        fun import(answer: Int) {
            val a = Robolectric.buildActivity(MainActivity::class.java, share).setup().get()
            dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            val edit = Robolectric.buildActivity(EditActivity::class.java, shadowOf(a).nextStartedActivity).setup().get()
            edit.findViewById<View>(R.id.save).performClick()
            assertFalse(edit.isFinishing)
            dialog().getButton(answer).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(edit.isFinishing)
        }
        import(AlertDialog.BUTTON_POSITIVE)
        assertEquals(listOf(2800), Store(app).plan.workouts.drop(3).map { it.metres })
        import(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(listOf(2800, 2800), Store(app).plan.workouts.drop(3).map { it.metres })
    }

    @Test fun halfHourWorkoutsOfOldVersionsAreGone() {
        fun old(metres: Int) = Workout("2. تحمل 30 د", "", listOf(SwimSet("x", 1, metres, 0)))
        fun upgraded(workouts: List<Workout>): List<Workout> {
            app.getSharedPreferences("swim", Context.MODE_PRIVATE).edit().clear()
                .putString("plan", SwimPlan(25, 0, workouts).toJson().toString()).commit()
            return Store(app).plan.workouts
        }
        val mine = Workout("ديالي", "", listOf(SwimSet("x", 2, 100, 0)))
        assertEquals(listOf(mine, old(1500)), upgraded(listOf(old(900), mine, old(1500))))
        assertEquals(SwimPlan.DEFAULT.workouts, upgraded(listOf(old(900))))
        Store(app).plan = SwimPlan(25, 0, listOf(old(900)))
        assertEquals("only once", listOf(old(900)), Store(app).plan.workouts)
    }

    private fun swim(session: Workout, at: Long = System.currentTimeMillis(), pool: Int = 25, seconds: (SwimSet) -> Int = { it.distance * 6 / 5 }) {
        val result = SwimResult(at, session.name, pool, 1_800_000, 130, 150, session.sets.flatMap { s ->
            List(s.reps) { RepResult(s.label, s.distance, s.distance / pool, seconds(s) * 1000L, s.distance * 4 / 5, 0) }
        })
        File(app.filesDir, "sessions").apply { mkdirs() }.resolve("${result.id}.json").writeText(result.toJson().toString())
    }

    private fun numbers() = Store(app).watchPlan().workouts.mapNotNull { MonthPlan.number(it.name) }

    @Test fun theMonthRunsFromTheStartToTheNextOne() {
        val a = Robolectric.buildActivity(MonthActivity::class.java).setup().get()
        a.shoot("phone-month-preview")
        assertEquals("nothing goes to the watch before the start", emptyList<Int>(), numbers())
        a.findViewById<View>(R.id.strong).performClick()
        assertNull(Store(app).month)
        a.findViewById<View>(R.id.start).performClick()
        assertEquals(MonthPlan.Level.STRONG, Store(app).month!!.level)
        assertEquals((1..7).toList(), numbers())
        assertEquals("the own workouts stay", 10, Store(app).watchPlan().workouts.size)

        a.findViewById<View>(R.id.medium).performClick()
        val month = Store(app).month!!
        swim(month.sessions[0])
        swim(month.sessions[1], at = System.currentTimeMillis() + 1)
        assertEquals((3..9).toList(), numbers())

        // The third one without the watch.
        val sessions = a.findViewById<ViewGroup>(R.id.sessions)
        fun row(n: Int) = (0 until sessions.childCount).map(sessions::getChildAt).filter { it.findViewById<View>(R.id.mark) != null }[n - 1]
        row(3).performClick()
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals((4..10).toList(), numbers())
        assertEquals("درتي 3 من 30", a.findViewById<TextView>(R.id.progressText).text.toString())
        a.shoot("phone-month")
        row(5).performClick()
        dialog().window!!.decorView.shoot("phone-month-session")
        Robolectric.buildActivity(MainActivity::class.java).setup().get().shoot("phone-main-month")

        Store(app).month = month.copy(marked = (1..29).toSet())
        swim(month.sessions[29], at = System.currentTimeMillis() + 2) { if (it.reps > 1) 60 else if (it.distance == 400) 480 else 225 }
        val end = Robolectric.buildActivity(MonthActivity::class.java).setup().get()
        end.shoot("phone-month-end")
        assertEquals(emptyList<Int>(), numbers())
        end.findViewById<View>(R.id.usePace).performClick()
        assertEquals(128, Store(app).plan.cssSec)
        end.findViewById<View>(R.id.start).performClick()
        val second = Store(app).month!!
        assertEquals("a fresh start", emptySet<Int>(), second.done(emptyList()))
        assertNotEquals("with new sessions", month.sessions[0].sets, second.sessions[0].sets)
    }

    @Test fun stoppingTheMonthTakesItOffTheWatch() {
        Store(app).startMonth(MonthPlan.Level.LIGHT)
        val a = Robolectric.buildActivity(MonthActivity::class.java).setup().get()
        a.findViewById<View>(R.id.stop).performClick()
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(Store(app).month)
        assertEquals(3, Store(app).watchPlan().workouts.size)
        assertEquals(View.GONE, a.findViewById<View>(R.id.running).visibility)
    }

    @Test fun renewingTheWatchKeepsItsPool() {
        val store = Store(app)
        store.startMonth(MonthPlan.Level.LIGHT)
        fun last(at: Long) = SwimResult(at, "x", 50, 1, 0, 0, emptyList())
        store.renewWatch(last(System.currentTimeMillis()))
        assertEquals("chosen on the watch", 50, store.plan.pool)
        store.plan = store.plan.copy(pool = 25)
        store.renewWatch(last(System.currentTimeMillis() - 60_000))
        assertEquals("chosen here after that swim", 25, store.plan.pool)
    }

    @Test fun aDrillGoesIntoAWorkout() {
        val a = Robolectric.buildActivity(DrillsActivity::class.java).setup().get()
        a.shoot("phone-drills")
        a.findViewById<View>(R.id.add).performClick()
        val choice = dialog().listView
        assertEquals("the own workouts and a new one", 4, choice.adapter.count)
        choice.performItemClick(null, 1, 1)
        val drill = Drills.GROUPS.first().second.first()
        assertEquals(drill.set, Store(app).plan.workouts[1].sets[1])
        a.findViewById<View>(R.id.add).performClick()
        dialog().listView.performItemClick(null, 3, 3)
        val new = Robolectric.buildActivity(EditActivity::class.java, shadowOf(a).nextStartedActivity).setup().get()
        new.findViewById<View>(R.id.save).performClick()
        assertEquals(drill.set, Store(app).plan.workouts.last().sets[1])
    }

    @Test fun progressOverSeveralSessions() {
        val day = 24 * 3600_000L
        val now = System.currentTimeMillis()
        val session = MonthPlan.sessions(MonthPlan.Level.MEDIUM).first { it.name.endsWith(" تحمل") }
        val pace = listOf(150, 146, 148, 142, 144, 140, 136, 138, 134)
        pace.forEachIndexed { i, p -> swim(session.copy(name = "${i + 1}/30 تحمل"), now - (pace.size - i) * 4 * day) { it.distance * p / 100 } }
        val a = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        a.shoot("phone-progress")
        val chart = a.findViewById<TrendChartView>(R.id.trend)
        assertTrue(chart.contentDescription.endsWith("2:14"))
        a.findViewById<View>(R.id.swolf).performClick()
        assertFalse(chart.contentDescription.contains(":14"))
        chart.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, chart.width - 50 * a.resources.displayMetrics.density, 50f, 0))
        assertEquals(0, chart.selected)
        a.shoot("phone-progress-swolf")
        a.findViewById<ViewGroup>(R.id.list).getChildAt(0).performClick()
        val detail = dialog()
        detail.window!!.decorView.shoot("phone-detail")
        assertTrue(detail.findViewById<TextView>(android.R.id.message)!!.text.contains("أسرع بـ 4 ث لكل 100 م"))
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
