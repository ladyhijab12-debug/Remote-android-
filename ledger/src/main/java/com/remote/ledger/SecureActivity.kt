package com.remote.ledger

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.remote.ledger.Ui.addFull

/** Base of every screen that shows the accounts: nothing is visible while the app is locked. */
abstract class SecureActivity : AppCompatActivity() {
    override fun onStart() {
        super.onStart()
        applyScreenHiding()
        val locked = AppLock.needsUnlock(this)
        // Not the window itself: Android makes it visible again on resume.
        findViewById<View>(android.R.id.content).visibility = if (locked) View.INVISIBLE else View.VISIBLE
        if (locked) startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    protected fun applyScreenHiding() {
        if (AppLock.hidesScreen(this)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/** Covers the app until the fingerprint or the phone's code is given. */
class LockActivity : AppCompatActivity() {
    private lateinit var prompt: BiometricPrompt

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = Ui.column(this, 32).apply { gravity = Gravity.CENTER; setBackgroundColor(Ui.BG) }
        col.addView(Ui.text(this, "🔒", 56f))
        col.addView(Ui.title(this, "حساباتي مسدود"))
        col.addFull(Ui.button(this, "🔓  حل التطبيق", Ui.GREEN) { ask() }, 16)
        setContentView(col)

        // Back leaves the app instead of showing the screen underneath.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { moveTaskToBack(true) }
        })
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                AppLock.unlocked()
                finish()
            }
        })
        if (savedInstanceState == null) ask()
    }

    override fun onStart() {
        super.onStart()
        if (!AppLock.needsUnlock(this)) finish()
    }

    private fun ask() = prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("حساباتي")
            .setSubtitle("حل بالبصمة ولا بالكود ديال التليفون")
            .setAllowedAuthenticators(AppLock.AUTHENTICATORS)
            .build()
    )
}
