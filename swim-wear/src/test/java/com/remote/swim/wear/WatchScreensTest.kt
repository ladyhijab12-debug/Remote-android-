package com.remote.swim.wear

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import com.remote.swim.core.Month
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Drives the real watch screens; pictures land in build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w192dp-h192dp-round-watch-xhdpi")
class WatchScreensTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @After fun stop() {
        SwimService.reset()
    }

    @Test fun mainScreenListsThePlan() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        // Three planned workouts and the free swim.
        assertEquals(4, activity.findViewById<android.view.ViewGroup>(R.id.workouts).childCount)
        activity.shoot("watch-main")
        activity.findViewById<View>(R.id.scroll).scrollTo(0, 420)
        activity.shoot("watch-main-2")
        activity.findViewById<View>(R.id.pool).performClick()
        assertEquals(50, Store(app).plan.pool)
        activity.findViewById<View>(R.id.lock).performClick()
        assertFalse(Store(app).swimLock)
    }

    @Test fun phonePlanIsNotReappliedOverALocalPoolChange() {
        val store = Store(app)
        val json = SwimPlan(33, 100, listOf(Workout("x", "", listOf(SwimSet("a", 1, 100, 0))))).toJson().toString()
        store.savePhonePlan(json)
        assertEquals(33, store.plan.pool)
        store.plan = store.plan.copy(pool = 25)
        store.savePhonePlan(json)
        assertEquals(25, store.plan.pool)
        store.savePhonePlan("garbage")
        assertEquals(25, store.plan.pool)
    }

    @Test fun theMonthFromThePhoneIsReadyToSwim() {
        val sessions = Month(MonthPlan.Level.MEDIUM, 0, 0, mapOf(1 to 0L, 2 to 0L, 3 to 0L)).next(emptyList())
        Store(app).savePhonePlan(SwimPlan.DEFAULT.copy(workouts = sessions + SwimPlan.DEFAULT.workouts).toJson().toString())
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val list = main.findViewById<android.view.ViewGroup>(R.id.workouts)
        assertEquals(8, list.childCount)
        assertTrue((list.getChildAt(0) as TextView).text.startsWith("4/16 هوائي طويل"))
        main.findViewById<View>(R.id.scroll).scrollTo(0, 60)
        main.shoot("watch-month")
        list.getChildAt(0).performClick()
        val ready = Robolectric.buildActivity(SwimActivity::class.java, shadowOf(main).nextStartedActivity).setup().get()
        ready.shoot("watch-month-ready")
        assertEquals("4/16 هوائي طويل", ready.text(R.id.title))
    }

    /** After every session the phone sends the next ones by itself, also while the list is on the screen. */
    @Test fun theListFollowsThePhoneAndATapOpensWhatItSays() {
        fun plan(vararg names: String) =
            SwimPlan(25, 0, names.map { Workout(it, "", listOf(SwimSet("a", 1, 100, 0))) }).toJson().toString()
        val store = Store(app)
        store.savePhonePlan(plan("أ", "ب"))
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val list = main.findViewById<android.view.ViewGroup>(R.id.workouts)
        val tapped = list.getChildAt(1)
        store.savePhonePlan(plan("ب", "ج"))
        // The finger was already on its way when the list changed.
        tapped.performClick()
        val ready = Robolectric.buildActivity(SwimActivity::class.java, shadowOf(main).nextStartedActivity).setup().get()
        assertEquals("ب", ready.text(R.id.title))
        assertTrue((list.getChildAt(0) as TextView).text.startsWith("ب"))
    }

    @Test fun wholeWorkoutWithTheButton() {
        val (controller, service) = startWorkout()
        val activity = controller.get()
        val e = SwimService.engine!!
        assertEquals("وجد راسك", activity.text(R.id.title))
        advance(2)
        activity.shoot("watch-countdown")
        advance(4)
        advance(27)
        e.onHeartRate(132)
        e.onLengths(1, SystemClock.elapsedRealtime())
        advance(1)
        activity.shoot("watch-swim")
        val ring = activity.findViewById<EdgeRing>(R.id.ring)
        assertEquals("one of two lengths", 0.5f, ring.progress)

        val arrived = e.stepElapsed(SystemClock.elapsedRealtime())
        activity.back()
        advance(1)
        assertEquals("راحة", activity.text(R.id.title))
        // The wait for a second press must not end up in the time.
        assertEquals(arrived, e.lastRep!!.timeMs)
        advance(4)
        activity.shoot("watch-rest")
        assertTrue("the rest runs out: ${ring.progress}", ring.progress in 0.6f..0.85f)
        advance(20)
        activity.shoot("watch-swim-manual")
        activity.back()
        advance(2)
        assertNull(SwimService.engine)
        assertEquals(100, SwimService.lastResult!!.distance)
        activity.shoot("watch-summary")

        // Water on the summary does not close it at once.
        activity.findViewById<View>(R.id.live).performClick()
        assertFalse(activity.isFinishing)
        activity.back()
        assertTrue(activity.isFinishing)
        service.destroy()
    }

    @Test fun waterDoesNothingButTwoPressesOpenTheMenu() {
        val (controller, service) = startWorkout()
        val activity = controller.get()
        val e = SwimService.engine!!
        advance(20)
        val menu = activity.findViewById<View>(R.id.menu)

        // Splashes: short touches, a sliding hand and two fingers.
        repeat(5) { activity.touch(MotionEvent.ACTION_DOWN); advance(1); activity.touch(MotionEvent.ACTION_UP) }
        activity.touch(MotionEvent.ACTION_DOWN)
        activity.touch(MotionEvent.ACTION_MOVE, 300f)
        advance(4)
        activity.touch(MotionEvent.ACTION_UP)
        assertEquals(View.GONE, menu.visibility)
        assertTrue(e.step is com.remote.swim.core.Step.Swim)

        activity.back(); activity.back()
        assertEquals(View.VISIBLE, menu.visibility)
        activity.shoot("watch-menu")
        assertEquals("the presses must not count as arriving", 0, e.distance)
        advance(11)
        assertEquals(View.GONE, menu.visibility)

        // The way in without a working button: a finger that rests on one spot.
        activity.touch(MotionEvent.ACTION_DOWN)
        advance(3)
        activity.touch(MotionEvent.ACTION_UP)
        assertEquals(View.VISIBLE, menu.visibility)
        val finish = activity.findViewById<View>(R.id.menuFinish)
        finish.performClick()
        assertFalse("ending takes a second tap", e.isFinished)
        finish.performClick()
        assertTrue(e.isFinished)
        service.destroy()
    }

    @Test fun screenThatGoesOffIsSwitchedOnAgain() {
        val (_, service) = startWorkout()
        advance(1)
        val power = app.getSystemService(PowerManager::class.java)
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)
        val before = ShadowPowerManager.getLatestWakeLock()
        shadowOf(power).turnScreenOn(false)
        advance(2)
        val after = ShadowPowerManager.getLatestWakeLock()
        assertNotSame(before, after)
        assertTrue(after.isHeld)
        SwimService.engine!!.finish(SystemClock.elapsedRealtime())
        advance(1)
        assertFalse("no screen lock may outlive the workout", after.isHeld)
        shadowOf(power).turnScreenOn(true)
        service.destroy()
    }

    @Test fun workoutComesBackAfterTheHomeButton() {
        val (controller, service) = startWorkout()
        advance(6)
        drainActivities()
        controller.pause().stop()                       // Home: the watch face is in front
        advance(3)
        val back = shadowOf(app).nextStartedActivity
        assertEquals(SwimActivity::class.java.name, back.component!!.className)
        // The system may refuse; then a full-screen notification offers the way back.
        advance(2)
        val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
        assertNotNull(notifications.getNotification(2)?.fullScreenIntent)
        controller.start().resume()
        advance(1)
        assertNull(notifications.getNotification(2))
        assertFalse(SwimService.engine!!.isFinished)

        // Three times in a row means it.
        repeat(2) {
            controller.pause().stop(); advance(1)
            if (it == 0) { controller.start().resume(); advance(1) }
        }
        drainActivities()
        advance(10)
        assertNull(shadowOf(app).nextStartedActivity)
        assertNotNull("the workout itself goes on", SwimService.engine)
        service.destroy()
    }

    @Test fun oneMorePressDoesNotCloseTheMenuAgain() {
        val (controller, service) = startWorkout()
        val activity = controller.get()
        advance(20)
        repeat(4) { activity.back() }
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.menu).visibility)
        advance(2)
        activity.back()
        assertEquals("later the button closes it", View.GONE, activity.findViewById<View>(R.id.menu).visibility)
        service.destroy()
    }

    @Test fun twoSlowPressesOpenTheMenu() {
        val (controller, service) = startWorkout()
        val activity = controller.get()
        advance(20)
        activity.back()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(800))
        activity.back()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.menu).visibility)
        assertEquals(0, SwimService.engine!!.distance)
        service.destroy()
    }

    @Test fun aTouchTellsHowToGetToTheMenu() {
        val (controller, service) = startWorkout()
        val activity = controller.get()
        advance(20)
        activity.touch(MotionEvent.ACTION_DOWN)
        advance(1)
        assertTrue(activity.text(R.id.hint), activity.text(R.id.hint).contains("خلي صبعك"))
        activity.shoot("watch-hold")
        activity.touch(MotionEvent.ACTION_UP)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.menu).visibility)
        advance(4)
        assertFalse(activity.text(R.id.hint).contains("خلي صبعك"))
        service.destroy()
    }

    @Test fun aPausedWorkoutWaitsAndLetsTheWatchGo() {
        val (controller, service) = startWorkout()
        val activity = controller.get()
        val e = SwimService.engine!!
        advance(20)
        repeat(2) { activity.back() }
        activity.findViewById<View>(R.id.menuPause).performClick()
        assertTrue(e.isPaused)
        val menu = activity.findViewById<View>(R.id.menu)
        val before = e.stepElapsed(SystemClock.elapsedRealtime())
        advance(30)
        assertEquals("going on and ending stay at hand", View.VISIBLE, menu.visibility)
        assertEquals(before, e.stepElapsed(SystemClock.elapsedRealtime()))
        activity.shoot("watch-paused")

        drainActivities()
        controller.pause().stop()
        advance(10)
        assertNull("a paused workout must not pull the swimmer back", shadowOf(app).nextStartedActivity)
        controller.start().resume()
        advance(1)
        assertEquals(View.VISIBLE, menu.visibility)
        activity.back()
        assertFalse(e.isPaused)
        assertEquals(View.GONE, menu.visibility)

        // And the short way to the end: menu, end, sure.
        advance(5)
        repeat(2) { activity.back() }
        repeat(2) { activity.findViewById<View>(R.id.menuFinish).performClick() }
        advance(1)
        assertNull(SwimService.engine)
        assertEquals("تبارك الله عليك", activity.text(R.id.title))
        service.destroy()
    }

    @Test fun withoutTheLockTheWatchMayLeave() {
        Store(app).swimLock = false
        val (controller, service) = startWorkout()
        advance(1)
        drainActivities()
        controller.pause().stop()
        advance(5)
        assertNull(shadowOf(app).nextStartedActivity)
        service.destroy()
    }

    @Test fun workoutIsAnOngoingActivity() {
        val (_, service) = startWorkout()
        val notification = shadowOf(service.get()).lastForegroundNotification
        assertNotNull(notification.contentIntent)
        assertTrue(notification.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(notification.extras.keySet().toString(), notification.extras.containsKey("android.wearable.ongoingactivities.EXTENSIONS"))
        service.destroy()
    }

    private fun startWorkout(): Pair<ActivityController<SwimActivity>, ServiceController<SwimService>> {
        val workout = Workout("عتبة", "وتيرة ثابتة", listOf(SwimSet("حرة بوتيرة صعيبة شوية", 2, 50, 20, Zone.THRESHOLD)))
        Store(app).plan = SwimPlan(25, 105, listOf(workout))
        val controller = Robolectric.buildActivity(
            SwimActivity::class.java, Intent().putExtra(SwimActivity.EXTRA_WORKOUT, workout.toJson().toString())
        ).setup()
        controller.get().shoot("watch-ready")
        controller.get().findViewById<View>(R.id.live).performClick()
        return controller to Robolectric.buildService(SwimService::class.java).create().startCommand(0, 1)
    }

    private fun drainActivities() {
        while (shadowOf(app).nextStartedActivity != null) Unit
    }

    private fun Activity.touch(action: Int, x: Float = 190f) {
        val now = SystemClock.uptimeMillis()
        dispatchTouchEvent(MotionEvent.obtain(now, now, action, x, 190f, 0))
    }

    private fun advance(seconds: Long) {
        repeat((seconds * 5).toInt()) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        }
    }

    private fun Activity.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun Activity.back() = onKeyDown(KeyEvent.KEYCODE_BACK, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))

    private fun Activity.shoot(name: String) {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val v = window.decorView
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
