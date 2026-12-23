package com.remote.swim.wear

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.PowerManager

/**
 * Keeps the workout on the screen. Water, a palm on the glass or a bumped Home button can switch the
 * screen off or show the watch face; this switches it on again and brings the workout back.
 *
 * Leaving [LEAVES_TO_QUIT] times within a short while counts as wanting to leave, until the workout is
 * opened again.
 */
class ScreenGuard(private val context: Context) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val leaves = ArrayDeque<Long>()
    private var screenLock: PowerManager.WakeLock? = null
    private var hiddenSince: Long? = null
    private var lastTry = 0L
    private var tries = 0
    private var alerted = false

    var letGo = false
        private set

    /** Call it a few times per second. [visible] tells whether the workout is on the screen. */
    fun check(now: Long, visible: Boolean, wanted: Boolean) {
        if (visible) letGo = false
        if (!wanted || letGo) return release()
        if (!power.isInteractive) {
            hiddenSince = null
            retry(now) { hold(wake = true) }
            return
        }
        hold(wake = false)
        if (visible) {
            hiddenSince = null
            tries = 0
            dismissAlert()
            return
        }
        val since = hiddenSince
        if (since == null) {
            hiddenSince = now
            leaves.addLast(now)
            while (now - leaves.first() > LEAVE_WINDOW_MS) leaves.removeFirst()
            if (leaves.size >= LEAVES_TO_QUIT) {
                leaves.clear()
                letGo = true
                release()
            }
            return
        }
        // Never cover a phone call.
        if (now - since < GRACE_MS || audio.mode != AudioManager.MODE_NORMAL) return
        retry(now) { runCatching { context.startActivity(workoutIntent(context)) } }
    }

    fun release() {
        screenLock?.let { if (it.isHeld) it.release() }
        screenLock = null
        hiddenSince = null
        tries = 0
        dismissAlert()
    }

    private fun retry(now: Long, action: () -> Unit) {
        if (now - lastTry < if (tries < FAST_TRIES) RETRY_MS else SLOW_RETRY_MS) return
        lastTry = now
        tries++
        action()
        // The system may silently refuse both; then a full-screen notification is the way back.
        if (tries > 1) alert()
    }

    @Suppress("DEPRECATION") // The window flag only works while the activity is in front.
    private fun hold(wake: Boolean) {
        if (!wake && screenLock?.isHeld == true) return
        screenLock?.let { if (it.isHeld) it.release() }
        screenLock = power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "swim:screen",
        ).apply { acquire(MAX_WORKOUT_MS) }
    }

    private fun alert() {
        if (alerted) return
        alerted = true
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "رجوع للسباحة", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(context, 1, workoutIntent(context), PendingIntent.FLAG_IMMUTABLE)
        notifications.notify(
            NOTIFICATION, Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("رجع للسباحة")
                .setContentText("الحصة مازال خدامة")
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .setFullScreenIntent(open, true)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun dismissAlert() {
        if (alerted) notifications.cancel(NOTIFICATION)
        alerted = false
    }

    companion object {
        const val LEAVES_TO_QUIT = 3
        const val MAX_WORKOUT_MS = 4 * 3600_000L
        private const val LEAVE_WINDOW_MS = 20_000L
        private const val GRACE_MS = 1000L
        private const val RETRY_MS = 1500L
        private const val SLOW_RETRY_MS = 10_000L
        private const val FAST_TRIES = 6
        private const val CHANNEL = "return"
        private const val NOTIFICATION = 2

        fun workoutIntent(context: Context): Intent = Intent(context, SwimActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        )
    }
}
