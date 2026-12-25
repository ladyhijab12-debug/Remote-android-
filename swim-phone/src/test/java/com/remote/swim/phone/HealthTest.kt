package com.remote.swim.phone

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.testing.FakeHealthConnectClient
import androidx.health.connect.client.testing.FakePermissionController
import androidx.health.connect.client.testing.stubs.Stub
import androidx.health.connect.client.time.TimeRangeFilter
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataItemAsset
import com.google.android.gms.wearable.PutDataMapRequest
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Sync
import kotlinx.coroutines.runBlocking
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
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.TimeZone

/** The way of a swim to Samsung Health. Health Connect is the stand-in that comes with the library. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w400dp-h900dp-xhdpi")
class HealthTest {
    private val app = RuntimeEnvironment.getApplication()
    private val permissions = FakePermissionController(grantAll = false)
    private val connect = FakeHealthConnectClient(app.packageName, Clock.systemUTC(), permissions)
    private val writing = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
    )
    private val realClient = healthClient
    private val realZone = TimeZone.getDefault()

    @Before fun connect() {
        healthClient = { connect }
        permissions.replaceGrantedPermissions(writing)
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+03:00"))
    }

    @After fun disconnect() {
        healthClient = realClient
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 34)
        TimeZone.setDefault(realZone)
    }

    private fun swum(day: Int, metres: Int = 1200, minutes: Int = 40): SwimResult {
        val at = LocalDate.of(2026, 11, day).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val reps = if (metres > 0) listOf(RepResult("حرة", metres, metres / 25, 1_500_000, 900, 0)) else emptyList()
        return SwimResult(at, "2/16 تحمل", 25, minutes * 60_000L, 128, 151, reps)
    }

    /** The same, already on the phone. */
    private fun swim(day: Int, metres: Int = 1200, minutes: Int = 40) = swum(day, metres, minutes)
        .also { File(app.filesDir, "sessions").apply { mkdirs() }.resolve("${it.id}.json").writeText(it.toJson().toString()) }

    private fun link() = runBlocking { Health(app).link() }
    private fun sync() = runBlocking { Health(app).sync() }

    private inline fun <reified T : Record> kept(): List<T> = runBlocking {
        connect.readRecords(ReadRecordsRequest(T::class, TimeRangeFilter.after(Instant.EPOCH))).records
    }

    private fun swims() = kept<ExerciseSessionRecord>().map { it.startTime.toEpochMilli() }.toSet()
    private fun metres() = kept<DistanceRecord>().map { it.distance.inMeters.toInt() }.sorted()

    @Test fun aSwimGoesWithItsNameTimeAndMetres() {
        val swim = swim(3)
        link()
        val session = kept<ExerciseSessionRecord>().single()
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, session.exerciseType)
        assertEquals("2/16 تحمل", session.title)
        assertEquals("2026-11-03T07:00:00Z", session.startTime.toString())
        assertEquals("2026-11-03T07:40:00Z", session.endTime.toString())
        assertEquals("the clock of the phone", listOf(ZoneOffset.ofHours(3), ZoneOffset.ofHours(3)), listOf(session.startZoneOffset, session.endZoneOffset))
        val distance = kept<DistanceRecord>().single()
        assertEquals(swim.distance.toDouble(), distance.distance.inMeters, 0.0)
        assertEquals("the same minutes", session.startTime to session.endTime, distance.startTime to distance.endTime)
        listOf(session.metadata, distance.metadata).forEach {
            assertEquals("measured by the watch", Device.TYPE_WATCH, it.device?.type)
            assertEquals(Metadata.RECORDING_METHOD_ACTIVELY_RECORDED, it.recordingMethod)
        }
    }

    @Test fun everySwimGoesOnce() {
        var sent = 0
        connect.overrides.insertRecords = Stub { sent++; null }
        swim(3)
        swim(5, metres = 1500)
        link()
        sync()
        assertEquals("the old ones too", listOf(1200, 1500), metres())
        assertEquals(2, sent)
        swim(6, metres = 2000)
        sync()
        assertEquals(listOf(1200, 1500, 2000), metres())
        assertEquals(3, sent)
    }

    @Test fun aSessionWithoutSwimmingStaysHere() {
        swim(3, metres = 0)
        swim(4, minutes = 0)
        swim(5)
        link()
        assertEquals(1, swims().size)
        assertEquals(listOf(1200), metres())
    }

    @Test fun nothingLeavesBeforeTheUserLinks() {
        swim(3)
        sync()
        assertEquals(emptySet<Long>(), swims())
        permissions.replaceGrantedPermissions(emptySet())
        link()
        assertEquals("not without the permission", emptySet<Long>(), swims())
        healthClient = { null }
        sync()
        healthClient = { connect }
        permissions.replaceGrantedPermissions(writing)
        sync()
        assertEquals(1, swims().size)
    }

    @Test fun oneThatIsRefusedGoesLaterAndHoldsUpNoOther() {
        val refused = swim(4)
        val others = setOf(swim(3), swim(5)).map { it.startedAt }.toSet()
        connect.overrides.insertRecords = Stub { records ->
            if ((records.first() as ExerciseSessionRecord).startTime.toEpochMilli() == refused.startedAt) throw IOException("busy")
            null
        }
        link()
        assertEquals(others, swims())
        connect.overrides.insertRecords = null
        sync()
        assertEquals(others + refused.startedAt, swims())
        assertEquals(3, metres().size)
    }

    @Test fun aSwimDeletedHereIsDeletedThere() {
        val wrong = swim(3)
        val right = swim(5, metres = 1500)
        link()
        Store(app).delete(wrong)
        connect.overrides.deleteRecords = Stub { throw IOException("busy") }
        sync()
        assertEquals(2, swims().size)
        connect.overrides.deleteRecords = null
        sync()
        assertEquals(setOf(right.startedAt), swims())
        assertEquals(listOf(1500), metres())
    }

    @Test fun aDamagedFileHereDeletesNothingThere() {
        val swim = swim(3)
        link()
        File(app.filesDir, "sessions/${swim.id}.json").writeText("{")
        sync()
        assertEquals(setOf(swim.startedAt), swims())
    }

    @Test fun afterAStopNothingGoesAndANewLinkCatchesUp() {
        val first = swim(3)
        link()
        Store(app).health = false
        val second = swim(5)
        Store(app).delete(first)
        sync()
        assertEquals(setOf(first.startedAt), swims())
        // Meanwhile the user emptied Health Connect, or changed the phone.
        swim(6).let { third ->
            link()
            assertEquals(setOf(second.startedAt, third.startedAt), swims())
            runBlocking { connect.deleteRecords(ExerciseSessionRecord::class, TimeRangeFilter.after(Instant.EPOCH)) }
            link()
            assertEquals(setOf(second.startedAt, third.startedAt), swims())
        }
    }

    /** As it lies in the storage that the phone shares with the watch. */
    private class FromWatch(swim: SwimResult) : DataItem {
        private val request = PutDataMapRequest.create(Sync.RESULT_PREFIX + swim.id)
            .apply { dataMap.putString(Sync.KEY_JSON, swim.toJson().toString()) }.asPutDataRequest()
        override fun getUri() = request.uri
        override fun getData() = request.data
        override fun setData(data: ByteArray?) = this
        override fun getAssets() = emptyMap<String, DataItemAsset>()
        override fun freeze() = this
        override fun isDataValid() = true
    }

    @Test fun aSwimFromTheWatchGoesOnByItself() {
        link()
        val service = Robolectric.buildService(ResultListenerService::class.java).create().get()
        service.receive(listOf(FromWatch(swum(3))))
        assertEquals("with the app closed", listOf(1200), metres())
    }

    @Test fun openingTheAppSendsWhatIsLeft() {
        link()
        swim(3)
        Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
        assertEquals(1, swims().size)
    }

    @Test fun deletingInTheResultsDeletesItThereToo() {
        swim(3)
        link()
        val a = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        a.findViewById<ViewGroup>(R.id.list).getChildAt(0).performClick()
        dialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals(emptySet<Long>(), swims())
        assertEquals(emptyList<Int>(), metres())
    }

    // The page and the card on the main page.

    private fun page() = Robolectric.buildActivity(HealthActivity::class.java).setup()
    private fun Activity.step(id: Int, part: Int) = findViewById<View>(id).findViewById<TextView>(part)
    private fun Activity.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun View.shown() = visibility == View.VISIBLE

    /** The page that opened last. */
    private fun Activity.opened(): Intent? = shadowOf(this).nextStartedActivity

    /** What the user answers on the sheet of Android. */
    private fun Activity.answer(yes: Boolean) {
        val request = shadowOf(this).lastRequestedPermission
        assertEquals("only to write", writing, request.requestedPermissions.toSet())
        permissions.replaceGrantedPermissions(if (yes) writing else emptySet())
        val result = if (yes) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        onRequestPermissionsResult(request.requestCode, request.requestedPermissions, IntArray(2) { result })
        idle()
    }

    private fun installSamsungHealth(mayRead: Boolean) = shadowOf(app.packageManager).run {
        installPackage(PackageInfo().apply {
            packageName = SAMSUNG
            applicationInfo = ApplicationInfo().also { it.packageName = SAMSUNG }
            requestedPermissions = if (mayRead) arrayOf("android.permission.health.READ_EXERCISE") else emptyArray()
        })
        val start = ComponentName(SAMSUNG, "$SAMSUNG.Home")
        addActivityIfNotPresent(start)
        addIntentFilterForActivity(start, IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            addCategory(Intent.CATEGORY_DEFAULT)
        })
    }

    @Test fun oneTapAndTheSwimsAreThere() {
        permissions.replaceGrantedPermissions(emptySet())
        swim(3)
        swim(5)
        installSamsungHealth(mayRead = false)
        val a = page().get()
        assertEquals("1", a.step(R.id.write, R.id.mark).text)
        listOf("البدء", "السماح").forEach { assertTrue("Android's own page says $it", it in a.step(R.id.write, R.id.about).text) }
        assertFalse("one step after the other", a.step(R.id.read, R.id.button).shown())
        assertFalse(a.findViewById<View>(R.id.stop).shown())
        a.shoot("phone-health-start")
        a.step(R.id.write, R.id.button).performClick()
        idle()
        assertEquals("nothing goes before the answer", emptySet<Long>(), swims())
        a.answer(yes = true)
        assertEquals(2, swims().size)
        assertEquals("✓", a.step(R.id.write, R.id.mark).text)
        assertFalse(a.step(R.id.write, R.id.button).shown())
        assertEquals("مشات جوج حصص", a.text(R.id.count))
        assertTrue(a.step(R.id.read, R.id.button).shown())
        a.shoot("phone-health-second")
    }

    @Test fun samsungHealthHasToBeAllowedToRead() {
        installSamsungHealth(mayRead = false)
        link()
        val controller = page()
        val a = controller.get()
        assertEquals("2", a.step(R.id.read, R.id.mark).text)
        listOf("Health Connect", "Santé Connect").forEach { assertTrue("$it, as the phone calls it", it in a.step(R.id.read, R.id.about).text) }
        a.step(R.id.read, R.id.button).performClick()
        assertEquals(SAMSUNG, a.opened()!!.component!!.packageName)
        controller.pause()
        installSamsungHealth(mayRead = true)
        controller.resume()
        idle()
        assertEquals("✓", a.step(R.id.read, R.id.mark).text)
        a.shoot("phone-health-done")
        a.step(R.id.read, R.id.button).performClick()
        assertEquals("to look at the swims", SAMSUNG, a.opened()!!.component!!.packageName)
    }

    @Test fun withoutSamsungHealthTheStoreOpens() {
        link()
        val a = page().get()
        assertEquals("read from the right", Layout.DIR_RIGHT_TO_LEFT, a.step(R.id.read, R.id.about).layout.getParagraphDirection(0))
        a.step(R.id.read, R.id.button).performClick()
        assertEquals("market://details?id=$SAMSUNG", a.opened()!!.dataString)
    }

    @Test fun whoRefusedCanStillAllowItInTheSettings() {
        permissions.replaceGrantedPermissions(emptySet())
        swim(3)
        val controller = page()
        val a = controller.get()
        a.step(R.id.write, R.id.button).performClick()
        idle()
        a.answer(yes = false)
        val dialog = dialog()
        val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        assertEquals("the whole text is there", 0, button.layout.getEllipsisCount(0))
        dialog.window!!.decorView.shoot("phone-health-refused")
        button.performClick()
        idle()
        a.opened()!!.let {
            assertEquals("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS", it.action)
            assertEquals("straight to the switches of this app", app.packageName, it.getStringExtra(Intent.EXTRA_PACKAGE_NAME))
        }
        controller.pause()
        permissions.replaceGrantedPermissions(writing)
        controller.resume()
        idle()
        assertEquals("✓", a.step(R.id.write, R.id.mark).text)
        assertEquals(1, swims().size)
    }

    @Test fun twoQuickTapsAskOnce() {
        permissions.replaceGrantedPermissions(emptySet())
        val a = page().get()
        // A finger reaches only a button that is enabled.
        repeat(2) { a.step(R.id.write, R.id.button).run { if (isEnabled) performClick() } }
        idle()
        assertNull("no word of a refusal", ShadowDialog.getLatestDialog())
        a.answer(yes = false)
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        assertTrue("another try is possible", a.step(R.id.write, R.id.button).isEnabled)
    }

    @Test fun stoppingIsOneTap() {
        link()
        val a = page().get()
        a.findViewById<View>(R.id.stop).performClick()
        idle()
        assertTrue(a.step(R.id.write, R.id.button).shown())
        swim(3)
        sync()
        assertEquals(emptySet<Long>(), swims())
        a.step(R.id.write, R.id.button).performClick()
        idle()
        assertEquals("the permission is still there", 1, swims().size)
        assertEquals("✓", a.step(R.id.write, R.id.mark).text)
    }

    @Test fun whatStillWaitsIsSaid() {
        connect.overrides.insertRecords = Stub { throw IOException("busy") }
        swim(3)
        swim(4, metres = 0)
        link()
        val controller = page()
        val a = controller.get()
        assertEquals("فالانتظار: حصة وحدة", a.text(R.id.count))
        connect.overrides.insertRecords = null
        controller.pause().resume()
        idle()
        assertEquals("مشات حصة وحدة", a.text(R.id.count))
    }

    @Test fun olderPhonesNeedHealthConnectFirst() {
        healthClient = { null }
        // Only the number: the whole Android 13 would be a big download for one test.
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 33)
        val a = page().get()
        a.step(R.id.write, R.id.button).performClick()
        assertEquals("market://details?id=com.google.android.apps.healthdata", a.opened()!!.dataString)
        a.shoot("phone-health-install")
    }

    @Test fun olderPhonesOpenTheirOwnSettings() {
        permissions.replaceGrantedPermissions(emptySet())
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 33)
        val a = page().get()
        a.step(R.id.write, R.id.button).performClick()
        idle()
        shadowOf(a).receiveResult(a.opened(), Activity.RESULT_CANCELED, null)
        idle()
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS, a.opened()!!.action)
    }

    @Test fun aPhoneWithoutHealthConnectSaysSo() {
        healthClient = { null }
        val a = page().get()
        assertFalse(a.step(R.id.write, R.id.button).shown())
        assertTrue(a.step(R.id.write, R.id.about).text.contains("ما فيهش Health Connect"))
    }

    @Test fun healthConnectFindsTheExplanationOfThePermission() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        assertEquals("only to write", writing, info.requestedPermissions!!.filter { it.contains(".health.") }.toSet())
        listOf(
            Intent("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"),
            Intent("android.intent.action.VIEW_PERMISSION_USAGE").addCategory("android.intent.category.HEALTH_PERMISSIONS"),
        ).forEach {
            val found = app.packageManager.queryIntentActivities(it.setPackage(app.packageName), 0).single().activityInfo
            assertEquals(HealthActivity::class.java.name, found.targetActivity ?: found.name)
            assertTrue("Health Connect opens it", found.exported)
        }
    }

    @Test fun theMainPageTellsHowItStands() {
        permissions.replaceGrantedPermissions(emptySet())
        installSamsungHealth(mayRead = false)
        swim(3)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = controller.get()
        fun card(part: Int) = a.step(R.id.health, part).text.toString()
        idle()
        assertEquals("ربطو باش كل سباحة تمشي ليه بوحدها", card(R.id.subtitle))
        a.findViewById<View>(R.id.health).performClick()
        assertEquals(HealthActivity::class.java.name, a.opened()!!.component!!.className)
        permissions.replaceGrantedPermissions(writing)
        link()
        controller.pause().resume()
        idle()
        assertEquals("باقية الخطوة 2", card(R.id.subtitle))
        installSamsungHealth(mayRead = true)
        controller.pause().resume()
        idle()
        assertEquals("كل سباحة كتمشي ليه بوحدها", card(R.id.subtitle))
        assertEquals("مشات حصة وحدة", card(R.id.detail))
        val title = a.step(R.id.health, R.id.title)
        assertTrue("on the right like the other cards", title.layout.getLineLeft(0) > title.width / 2)
        a.shoot("phone-main-health")
    }

    private companion object {
        const val SAMSUNG = "com.sec.android.app.shealth"
    }
}
