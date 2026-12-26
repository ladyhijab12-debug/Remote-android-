package com.remote.swim.phone

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimResult
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.LocalDateTime

fun idle() = shadowOf(Looper.getMainLooper()).idle()

fun dialog(): AlertDialog {
    idle()
    return ShadowDialog.getLatestDialog() as AlertDialog
}

fun Activity.shoot(name: String) = window.decorView.shoot(name)

/** Saves a picture of this view in build/screens. */
fun View.shoot(name: String) {
    idle()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    draw(Canvas(bitmap))
    File("build/screens").mkdirs()
    File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

inline fun <reified A : Activity> open(): A = Robolectric.buildActivity(A::class.java).setup().get()

fun View.text(id: Int) = findViewById<TextView>(id).text.toString()
fun Activity.text(id: Int) = window.decorView.text(id)

/** A swim of one evening in March. */
fun swim(day: Int, metres: Int, minutes: Int) = SwimResult(
    LocalDateTime.of(2026, 3, day, 18, 30).atZone(zone).toInstant().toEpochMilli(), "تحمل", 25, minutes * 60_000L, 0, 0,
    listOf(RepResult("حرة", metres, metres / 25, metres * 1200L, 0, 0)),
)

/** Puts swims of the watch on the phone. */
fun keep(vararg swims: SwimResult) = swims.forEach {
    File(RuntimeEnvironment.getApplication().filesDir, "sessions").apply { mkdirs() }.resolve("${it.id}.json").writeText(it.toJson().toString())
}

/** What the card with everything says, such as "2.4 كلم · 2 سباحات · 1:05 ساعة". */
fun View.totals() = listOf(R.id.distance to R.id.distanceUnit, R.id.swims to R.id.swimsUnit, R.id.time to R.id.timeUnit)
    .joinToString(" · ") { (number, unit) -> "${text(number)} ${text(unit)}" }

fun Activity.totals() = findViewById<View>(R.id.totals).totals()

/** Puts an app with the name of Samsung Health on the phone. */
fun installSamsungHealth(mayRead: Boolean = false) = shadowOf(RuntimeEnvironment.getApplication().packageManager).run {
    installPackage(PackageInfo().apply {
        packageName = Health.SAMSUNG
        applicationInfo = ApplicationInfo().also { it.packageName = Health.SAMSUNG }
        requestedPermissions = if (mayRead) arrayOf("android.permission.health.READ_EXERCISE") else emptyArray()
    })
    val start = ComponentName(Health.SAMSUNG, "${Health.SAMSUNG}.Home")
    addActivityIfNotPresent(start)
    addIntentFilterForActivity(start, IntentFilter(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        addCategory(Intent.CATEGORY_DEFAULT)
    })
}
