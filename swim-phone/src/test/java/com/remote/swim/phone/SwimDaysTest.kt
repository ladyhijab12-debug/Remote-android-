package com.remote.swim.phone

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.TextView
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimResult
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.DayOfWeek
import java.time.DayOfWeek.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Swim days, the calendar and the reminder. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h2700dp-xhdpi")
class SwimDaysTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val zone = ZoneId.systemDefault()
    private fun at(day: Int, hour: Int) = LocalDate.of(2027, 1, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    /** It is Monday, the 4th of January 2027, nine o'clock. */
    private var time = at(4, 9)

    @Before fun setTheClock() {
        now = { time }
    }

    @After fun resetTheClock() {
        now = System::currentTimeMillis
    }

    private fun month() = Robolectric.buildActivity(MonthActivity::class.java).setup().get()
    private fun MonthActivity.tap(id: Int) = findViewById<View>(id).performClick()
    private fun MonthActivity.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun MonthActivity.row(n: Int) = findViewById<ViewGroup>(R.id.sessions)
        .let { list -> (0 until list.childCount).map(list::getChildAt).filter { it.findViewById<View>(R.id.mark) != null }[n - 1] }
    private fun MonthActivity.day(n: Int) = row(n).findViewById<TextView>(R.id.day).text.toString()
    private fun MonthActivity.date(text: String) = ArrayList<View>().also {
        findViewById<View>(R.id.calendar).findViewsWithText(it, text, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
    }.single()

    private fun swim(n: Int, at: Long) {
        val session = Store(app).month!!.sessions[n - 1]
        val result = SwimResult(at, session.name, 25, 1_800_000, 130, 150, listOf(RepResult("x", session.metres, 1, 1000, 1, 0)))
        File(app.filesDir, "sessions").apply { mkdirs() }.resolve("${result.id}.json").writeText(result.toJson().toString())
    }

    private val fourDays = listOf(R.id.monday, R.id.tuesday, R.id.thursday, R.id.saturday)

    @Test fun everySessionGetsItsDate() {
        Store(app).startMonth(MonthPlan.Level.MEDIUM)
        val a = month()
        assertEquals("no days, no dates", View.GONE, a.row(1).findViewById<View>(R.id.day).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.calendar).visibility)
        fourDays.forEach { a.tap(it) }
        assertEquals(setOf(MONDAY, TUESDAY, THURSDAY, SATURDAY), Store(app).days)
        assertEquals(listOf("اليوم", "غدا", "الخميس\n7 يناير", "السبت\n9 يناير"), (1..4).map { a.day(it) })
        assertTrue(a.text(R.id.daysDetail), a.text(R.id.daysDetail).contains("السبت 30 يناير"))
        a.tap(R.id.saturday)
        assertEquals("الإثنين\n11 يناير", a.day(4))
        a.tap(R.id.saturday)

        swim(1, at(4, 10))
        time = at(7, 9)
        val later = month()
        assertEquals("a missed day moves the rest", listOf("اليوم", "السبت\n9 يناير"), (2..3).map { later.day(it) })
        assertEquals("done", View.GONE, later.row(1).findViewById<View>(R.id.day).visibility)
        later.shoot("phone-days")
        Robolectric.buildActivity(MainActivity::class.java).setup().get().let {
            val card = it.findViewById<View>(R.id.month).findViewById<TextView>(R.id.subtitle).text
            assertTrue("$card", card.contains("2/16 تحمل") && card.endsWith("اليوم"))
        }
    }

    @Test fun theCalendarShowsWhatWasSwumAndWhatComes() {
        Store(app).startMonth(MonthPlan.Level.MEDIUM)
        Store(app).days = setOf(MONDAY, TUESDAY, THURSDAY, SATURDAY)
        swim(1, at(4, 10))
        val a = month()
        assertEquals("يناير 2027", a.text(R.id.calendarTitle))
        assertNotNull(a.date("4 يناير، درتي 1/16 تقنية"))
        a.date("5 يناير، الجاية 2/16 تحمل").performClick()
        val page = Robolectric.buildActivity(SessionActivity::class.java, shadowOf(a).nextStartedActivity).setup().get()
        assertEquals("2/16 تحمل", page.findViewById<TextView>(R.id.title).text.toString())
        a.tap(R.id.calendarNext)
        assertEquals("فبراير 2027", a.text(R.id.calendarTitle))
        a.tap(R.id.calendarPrevious)
        a.tap(R.id.calendarPrevious)
        assertEquals("دجنبر 2026", a.text(R.id.calendarTitle))
    }

    @Test fun theDatesAreThereBeforeTheStart() {
        Store(app).days = setOf(WEDNESDAY)
        val a = month()
        assertEquals("الأربعاء\n6 يناير", a.day(1))
        assertNull(Store(app).month)
    }

    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private fun alarm() = alarms.peekNextScheduledAlarm()?.triggerAtMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime().toString() }
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    /** The alarm goes off: what it does then. */
    private fun ring() {
        val next = alarms.peekNextScheduledAlarm()!!
        time = next.triggerAtMs + 1000
        next.operation!!.send()
        idle()
    }

    @Test fun theReminderAsksOnceAndComesOnSwimDays() {
        Store(app).startMonth(MonthPlan.Level.MEDIUM)
        val a = month()
        a.tap(R.id.remind)
        assertFalse("first the days", a.findViewById<CompoundButton>(R.id.remind).isChecked)
        a.tap(R.id.monday)
        a.tap(R.id.thursday)
        a.tap(R.id.remind)
        val request = shadowOf(a).lastRequestedPermission
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), request.requestedPermissions.toList())
        assertNull(alarm())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        a.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(PackageManager.PERMISSION_GRANTED))
        idle()
        assertTrue(a.findViewById<CompoundButton>(R.id.remind).isChecked)
        assertEquals("2027-01-04T18:00", alarm())

        a.tap(R.id.remindTime)
        idle()
        val picker = ShadowDialog.getLatestDialog() as TimePickerDialog
        picker.updateTime(17, 30)
        picker.getButton(TimePickerDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("17:30", a.text(R.id.remindTime))
        assertEquals("2027-01-04T17:30", alarm())

        ring()
        val text = shadowOf(notifications.single())
        assertEquals("اليوم نهار السباحة", text.contentTitle.toString())
        assertTrue("${text.contentText}", text.contentText.contains("1/16 تقنية"))
        assertEquals("the next one", "2027-01-07T17:30", alarm())
        val opened = shadowOf(notifications.single().contentIntent).savedIntents.last()
        assertEquals(SessionActivity::class.java.name, opened.component!!.className)

        a.tap(R.id.remind)
        assertNull(alarm())
    }

    private fun remind(vararg days: DayOfWeek) {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Store(app).days = days.toSet()
        Store(app).reminder = true
        Reminder.set(app)
    }

    @Test fun whoSwamAlreadyIsNotReminded() {
        Store(app).startMonth(MonthPlan.Level.MEDIUM)
        remind(MONDAY)
        swim(1, at(4, 12))
        ring()
        assertEquals(emptyList<Any>(), notifications)
        assertEquals("2027-01-11T18:00", alarm())
    }

    @Test fun theReminderIsSetAgainAfterARestart() {
        remind(TUESDAY)
        app.getSystemService(AlarmManager::class.java).cancel(alarms.peekNextScheduledAlarm()!!.operation!!)
        assertNull(alarm())
        app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(app.packageName))
        idle()
        assertEquals("2027-01-05T18:00", alarm())
        assertEquals("only the alarm itself speaks", emptyList<Any>(), notifications)
        ring()
        assertEquals("also without a month", "اليوم نهار السباحة", shadowOf(notifications.single()).contentTitle.toString())
    }

    @Test fun aMonthOfThirtySessionsBecomesOneOfSixteen() {
        val prefs = app.getSharedPreferences("swim", Context.MODE_PRIVATE)
        fun upgrade(month: String) = Store(app).also { prefs.edit().clear().putString("month", month).commit() }.let { Store(app) }
        val old = """{"level":"STRONG","round":0,"start":1000,"marked":[1,2]}"""
        val store = upgrade(old)
        assertEquals(setOf(1, 2), store.month!!.done(emptyList()))
        assertEquals(listOf(3, 4, 5, 6), store.watchPlan().workouts.mapNotNull { MonthPlan.number(it.name) })
        store.month = store.month!!.copy(marked = emptyMap())
        assertEquals("only once", emptySet<Int>(), Store(app).month!!.done(emptyList()))
    }
}
