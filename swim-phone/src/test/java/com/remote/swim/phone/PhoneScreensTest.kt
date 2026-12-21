package com.remote.swim.phone

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.remote.swim.core.Programs
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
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

    private fun saveResult() {
        val result = SwimResult(
            System.currentTimeMillis() - 3600_000, "2. تحمل", 25, 1_500_000, 128, 151,
            List(4) { RepResult("حرة ثابتة", 100, 4, 118_000L + it * 1000, 40, 115_000) },
        )
        val dir = File(app.filesDir, "sessions").apply { mkdirs() }
        File(dir, "${result.id}.json").writeText(result.toJson().toString())
    }

    @Test fun mainScreen() {
        saveResult()
        Store(app).plan = SwimPlan.DEFAULT.copy(cssSec = 105)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(3, a.findViewById<ViewGroup>(R.id.workouts).childCount)
        assertEquals("400 م", a.findViewById<TextView>(R.id.weekDistance).text.toString())
        a.shoot("phone-main")
        a.findViewById<View>(R.id.advanced).performClick()
        assertEquals(Programs.ADVANCED, Store(app).plan.workouts)
        a.findViewById<View>(R.id.pool50).performClick()
        assertEquals(50, Store(app).plan.pool)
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
        val a = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        val list = a.findViewById<ViewGroup>(R.id.list)
        assertEquals(1, list.childCount)
        a.shoot("phone-history")
        list.getChildAt(0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog())
    }

    private fun Activity.shoot(name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        val v = window.decorView
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
