package com.remote.ledger

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL

/** Starts [AppLock] with the process, before any screen. */
class LedgerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(AppLock)
    }
}

/**
 * Keeps the accounts closed until the phone's owner unlocks them (fingerprint, face or the phone's
 * own code). Asked again after [GRACE_MS] outside the app: long enough to pick a file or share.
 */
object AppLock : Application.ActivityLifecycleCallbacks {
    const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    private const val GRACE_MS = 60_000L
    private const val PREFS = "protection"
    private const val KEY_LOCK = "lock"
    private const val KEY_HIDE = "hide"

    private var unlocked = false
    private val visibleScreens = mutableSetOf<Activity>()
    private var leftAt = 0L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isOn(ctx: Context) = prefs(ctx).getBoolean(KEY_LOCK, true)
    fun setOn(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(KEY_LOCK, on).apply()

    /** Hide the accounts from screenshots and from the recent apps screen. */
    fun hidesScreen(ctx: Context) = prefs(ctx).getBoolean(KEY_HIDE, true)
    fun setHidesScreen(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(KEY_HIDE, on).apply()

    /** False on a phone without any screen lock: there is nothing to ask for. */
    fun phoneHasLock(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun needsUnlock(ctx: Context) = !unlocked && isOn(ctx) && phoneHasLock(ctx)

    fun unlocked() { unlocked = true }

    override fun onActivityStarted(activity: Activity) {
        if (visibleScreens.isEmpty() && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) unlocked = false
        visibleScreens += activity
    }

    override fun onActivityStopped(activity: Activity) {
        visibleScreens -= activity
        if (visibleScreens.isEmpty()) leftAt = SystemClock.elapsedRealtime()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
