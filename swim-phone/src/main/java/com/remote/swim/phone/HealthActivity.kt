package com.remote.swim.phone

import android.content.Intent
import android.health.connect.HealthConnectManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Tone
import com.remote.swim.phone.databinding.ActivityHealthBinding
import com.remote.swim.phone.databinding.RowStepBinding
import kotlinx.coroutines.launch

/**
 * The link to Samsung Health, one step after the other.
 * Android opens this page too, when the user wants to know what the permission is for.
 */
class HealthActivity : AppCompatActivity() {
    private lateinit var ui: ActivityHealthBinding
    private val store by lazy { Store(this) }
    private val health by lazy { Health(this) }
    private val ask = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        refresh()
        if (!it.containsAll(Health.PERMISSIONS)) explain()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityHealthBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.title.paintTitle()
        ui.write.name.text = "سمح لهاد التطبيق يكتب السباحة"
        ui.read.name.text = "سمح لـ Samsung Health يقراها"
        ui.stop.setOnClickListener {
            store.health = false
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
        refresh()
    }

    private fun refresh() = lifecycleScope.launch {
        render()
        health.sync()
        render()
    }

    private fun link() = lifecycleScope.launch {
        // Android takes a second tap for a refusal.
        ui.write.button.isEnabled = false
        health.link()
        if (health.allowed()) render() else ask.launch(Health.PERMISSIONS)
    }

    /** After two refusals Android does not ask any more. */
    private fun explain() {
        MaterialAlertDialogBuilder(this)
            .setMessage("بلا الإذن السباحة ما غاديش تمشي. تقدر تعطيه حتى من Health Connect: شعل الكل ديال «${getString(R.string.app_name)}».")
            .setPositiveButton("حل الإعدادات") { _, _ -> open(settings()) }
            .setNegativeButton("لا", null)
            .show()
    }

    /** Straight to the switches of this app. Up to Android 13 there is only the first page. */
    private fun settings() =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        else Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS).putExtra(Intent.EXTRA_PACKAGE_NAME, packageName)

    private suspend fun render() {
        val linked = health.linked()
        ui.write.done(linked, "1")
        when {
            linked -> ui.write.show(null, null) {}
            healthClient(this) != null ->
                ui.write.show("أول مرة كتبان صفحة ديال Health Connect: ورك على البدء. ومن بعد شعل الكل، وورك على السماح.", "سمح ليه") { link() }
            Build.VERSION.SDK_INT in Build.VERSION_CODES.P..Build.VERSION_CODES.TIRAMISU ->
                ui.write.show("هاد التليفون خاصو Health Connect ديال Google هو الأول.", "ثبت Health Connect") { openStore(HEALTH_CONNECT) }
            else -> ui.write.show("هاد التليفون ما فيهش Health Connect، والربط ما يمكنش.", null) {}
        }

        val samsung = packageManager.getLaunchIntentForPackage(Health.SAMSUNG)
        val reads = linked && health.samsungReads() == true
        ui.read.done(reads, "2")
        when {
            !linked -> ui.read.show(null, null) {}
            samsung == null ->
                ui.read.show("هاد التليفون ما فيهش Samsung Health.", "ثبت Samsung Health") { openStore(Health.SAMSUNG) }
            else -> ui.read.show(HOW_TO_READ.takeUnless { reads }, "حل Samsung Health") { open(samsung) }
        }

        listOf(ui.count, ui.hint, ui.stop).forEach { it.visibility = if (linked) View.VISIBLE else View.GONE }
        ui.count.text = health.progress()
    }

    private fun RowStepBinding.done(done: Boolean, number: String) = mark.paintMark(Tone.ENDURANCE.takeIf { done }, if (done) "✓" else number)

    private fun RowStepBinding.show(text: String?, action: String?, onClick: () -> Unit) {
        about.text = text
        about.visibility = if (text != null) View.VISIBLE else View.GONE
        button.text = action
        button.visibility = if (action != null) View.VISIBLE else View.GONE
        button.isEnabled = true
        button.paint(Tone.ENDURANCE)
        button.setOnClickListener { onClick() }
    }

    private fun openStore(app: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$app")))

    private companion object {
        const val HEALTH_CONNECT = "com.google.android.apps.healthdata"
        const val HOW_TO_READ = "تماك ورك على الثلاث نقط الفوق، ومن بعد الإعدادات، ومن بعد Health Connect (بالفرنسية Santé Connect). شعل الكل، وورك على السماح."
    }
}
