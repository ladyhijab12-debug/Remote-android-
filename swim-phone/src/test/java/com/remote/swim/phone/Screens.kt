package com.remote.swim.phone

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AlertDialog
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import java.io.File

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
