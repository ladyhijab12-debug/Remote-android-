package com.remote.swim.phone

import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.remote.swim.core.Stats
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Total
import com.remote.swim.phone.databinding.ActivityOlderBinding
import com.remote.swim.phone.databinding.DialogByHandBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Adds the swims from before this app to the total: out of the folder that Samsung Health makes, or as numbers that the user writes. */
class OlderActivity : AppCompatActivity() {
    private lateinit var ui: ActivityOlderBinding
    private val store by lazy { Store(this) }
    private val choose = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) read(it) }
    private var reading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityOlderBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.title.paintTitle()
        ui.download.name.text = "نزل البيانات من Samsung Health"
        ui.folder.name.text = "ختار الدوسي Samsung Health"
        ui.byHand.name.text = "كتب شحال سبحت"
        ui.remove.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setMessage("واش تمسح السباحات ديال Samsung Health من المجموع؟")
                .setPositiveButton("مسح") { _, _ ->
                    store.older = emptyList()
                    render()
                }
                .setNegativeButton("لا", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        applyScreenOn(store)
        render()
    }

    private fun render() {
        val older = store.older.without(store.results())
        ui.download.done(older.isNotEmpty(), "1")
        val samsung = packageManager.getLaunchIntentForPackage(Health.SAMSUNG)
        if (samsung == null) ui.download.show("هاد التليفون ما فيهش Samsung Health.", null) {}
        else ui.download.show(HOW_TO_DOWNLOAD, "حل Samsung Health") { open(samsung) }
        ui.folder.done(older.isNotEmpty(), "2")
        ui.folder.show(HOW_TO_CHOOSE, if (reading) "كنقرا السباحات…" else "ختار الدوسي") { choose.launch(SAMSUNG_FOLDER) }
        ui.folder.button.isEnabled = !reading
        for (view in listOf(ui.found, ui.tidy, ui.remove)) view.visibility = if (older.isEmpty()) View.GONE else View.VISIBLE
        if (older.isNotEmpty()) ui.found.text = describe(older)

        val byHand = store.byHand
        val written = byHand != Total()
        ui.byHand.done(written, "+")
        ui.byHand.show(
            when {
                !written -> "شي سباحات ما مسجلينش فـ Samsung Health؟ كتب شحال تقريبا."
                older.isEmpty() -> "زدتي ${byHand.said()}."
                else -> "زدتي ${byHand.said()}. إلا كانو فيهم شي سباحات اللي جاو من Samsung Health، نقصهم من هنا باش ما يتحسبوش جوج مرات."
            },
            if (written) "بدل الأرقام" else "كتب الأرقام",
        ) { write() }
    }

    private fun describe(older: List<SwimResult>): String {
        val (first, last) = listOf(older.first(), older.last()).map { day(it.startedAt) }
        val bare = older.count { it.distance == 0 }
        return "تزادو ${Stats.total(older).said()}\n" + (if (first == last) "نهار $first" else "من $first حتى $last") +
            if (bare > 0) "\n$bare منهم بلا مسافة" else ""
    }

    private fun read(folder: Uri) = lifecycleScope.launch {
        reading = true
        render()
        // Null also when Android does not let the app read there.
        val swims = withContext(Dispatchers.IO) { runCatching { SamsungFolder(contentResolver, folder).swims() }.getOrNull() }
        reading = false
        when {
            swims == null -> say(NOT_THERE)
            swims.isEmpty() -> say("هاد الدوسي ما فيه حتى سباحة. تقدر تزيدهم بيدك لتحت.")
            else -> {
                store.older = swims
                if (store.older.isEmpty()) say("هاد السباحات كاملين محسوبين ديجا.")
            }
        }
        render()
    }

    private fun write() {
        val fields = DialogByHandBinding.inflate(layoutInflater)
        val before = store.byHand
        fun EditText.start(with: String) = setText(with.takeIf { it != "0" })
        fields.km.start(before.metres.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString())
        fields.count.start("${before.swims}")
        fields.hours.start("${before.minutes / 60}")
        fun EditText.number() = text.toString().toIntOrNull() ?: 0
        MaterialAlertDialogBuilder(this)
            .setTitle("شحال سبحتي قبل؟")
            .setView(fields.root)
            .setPositiveButton("سجّل") { _, _ ->
                store.byHand = Total(metres(fields.km.text.toString()), fields.count.number(), fields.hours.number() * 60)
                render()
            }
            .setNegativeButton("لا", null)
            .show()
    }

    private fun say(text: String) {
        MaterialAlertDialogBuilder(this).setMessage(text).setPositiveButton("واخا", null).show()
    }

    private companion object {
        const val HOW_TO_DOWNLOAD = "• تماك ورك على الثلاث نقط الفوق، ومن بعد الإعدادات.\n" +
            "• ورك على Download personal data (بالفرنسية Télécharger les données personnelles).\n" +
            "• ورك على التنزيل، تسنى حتى يسالي، ورجع لهنا."
        const val HOW_TO_CHOOSE = "كيتحل الدوسي Samsung Health اللي فالتنزيلات. ورك على «استخدام هذا المجلد» (بالفرنسية Utiliser ce dossier)، ومن بعد السماح."
        const val NOT_THERE = "ما لقيناش السباحات فهاد الدوسي. دير الخطوة 1 هي الأولى، ومن بعد ختار الدوسي «Samsung Health» اللي فالتنزيلات."

        /** Where Samsung Health puts it. The page of Android opens there. */
        val SAMSUNG_FOLDER: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/Samsung Health")
    }
}

/** Kilometres the way they are typed, such as 42.5 or 42,5. Anything else is 0. */
fun metres(km: String): Int {
    val parts = km.split('.', ',', '٫')
    val whole = parts.first().ifEmpty { "0" }.toIntOrNull()
    val rest = parts.drop(1).joinToString("|").padEnd(3, '0').take(3).toIntOrNull()
    return if (whole == null || rest == null) 0 else whole.coerceIn(0, 99_999) * 1000 + rest
}
