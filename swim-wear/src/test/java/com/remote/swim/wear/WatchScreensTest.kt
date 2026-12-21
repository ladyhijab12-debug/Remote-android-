package com.remote.swim.wear

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimSet
import com.remote.swim.core.Workout
import com.remote.swim.core.Zone
import org.junit.After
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
import java.time.Duration

/** Drives the real watch screens; pictures land in build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w192dp-h192dp-round-watch-xhdpi")
class WatchScreensTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @After fun stop() {
        SwimService.engine?.finish(SystemClock.elapsedRealtime())
        SwimService.clearResult()
    }

    @Test fun mainScreenListsThePlan() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        // Three planned workouts plus the free swim.
        assertEquals(4, activity.findViewById<android.view.ViewGroup>(R.id.workouts).childCount)
        activity.shoot("watch-main")
        activity.findViewById<View>(R.id.pool).performClick()
        assertEquals(50, Store(app).plan.pool)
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

    @Test fun wholeWorkoutWithTheButton() {
        Store(app).plan = SwimPlan(25, 105, listOf(
            Workout("عتبة", "وتيرة ثابتة", listOf(SwimSet("حرة بوتيرة صعيبة شوية", 2, 50, 20, Zone.THRESHOLD)))
        ))
        val activity = Robolectric.buildActivity(
            SwimActivity::class.java, Intent().putExtra(SwimActivity.EXTRA_INDEX, 0)
        ).setup().get()
        activity.shoot("watch-ready")
        activity.findViewById<View>(R.id.live).performClick()
        val service = Robolectric.buildService(SwimService::class.java).create().startCommand(0, 1)
        advance(30)
        val e = SwimService.engine!!
        e.onHeartRate(132)
        e.onLengths(1, SystemClock.elapsedRealtime())
        advance(1)
        activity.shoot("watch-swim")

        // A tap (water) must do nothing, a long press opens the menu.
        activity.findViewById<View>(R.id.live).performClick()
        assertEquals(1, e.lengths)
        activity.findViewById<View>(R.id.live).performLongClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.menu).visibility)
        activity.shoot("watch-menu")
        advance(9)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.menu).visibility)

        activity.back()
        assertEquals("راحة", activity.text(R.id.title))
        advance(5)
        activity.shoot("watch-rest")
        advance(20)
        activity.back()
        advance(1)
        assertNull(SwimService.engine)
        assertEquals(100, SwimService.lastResult!!.distance)
        activity.shoot("watch-summary")
        assertFalse(activity.isFinishing)
        activity.back()
        assertTrue(activity.isFinishing)
        service.destroy()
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
