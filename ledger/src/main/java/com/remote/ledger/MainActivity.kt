package com.remote.ledger

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.remote.ledger.Ui.addFull
import com.remote.ledger.Ui.addWeighted
import com.remote.ledger.Ui.dh
import com.remote.ledger.core.Ledger
import com.remote.ledger.core.NoteParser
import com.remote.ledger.core.Party
import java.io.File
import java.time.LocalDate

/** Home: where the money is, and the buttons to everything else. */
class MainActivity : AppCompatActivity() {

    private enum class Period(val label: String) { TODAY("اليوم"), MONTH("هاد الشهر"), YEAR("هاد العام"), ALL("الكل") }

    private var period = Period.MONTH
    private lateinit var stats: LinearLayout
    private lateinit var cloudCard: LinearLayout

    /** New backup file (the user picks Google Drive in the file picker). */
    private val createCloudFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            CloudBackup.link(this, uri)
            CloudBackup.requestSave(this, 0)
            Toast.makeText(this, "تربط ✅ دابا كل تبديل كيتحفظ فـ Drive", Toast.LENGTH_LONG).show()
            refreshCloud()
        }
    }

    /** Existing backup (new phone): link to it and bring its operations back. */
    private val openCloudFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            CloudBackup.link(this, uri)
            refreshCloud()
            startActivity(Intent(this, ImportActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        period = Period.valueOf(getPreferences(MODE_PRIVATE).getString("period", Period.MONTH.name)!!)

        val col = Ui.scrollScreen(this)
        col.addView(Ui.title(this, "حساباتي"))

        stats = Ui.column(this, 0)
        col.addFull(stats, 0)

        val group = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val ids = Period.entries.associateWith { p ->
            MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId(); text = p.label; isAllCaps = false; minWidth = 0
                group.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
            }.id
        }
        group.check(ids.getValue(period))
        group.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                period = ids.entries.first { it.value == id }.key
                getPreferences(MODE_PRIVATE).edit().putString("period", period.name).apply()
                refresh()
            }
        }
        col.addFull(group, 12)
        periodStats = Ui.column(this, 0)
        col.addFull(periodStats, 0)

        col.addFull(Ui.button(this, "➕  زيد عملية", Ui.GREEN) {
            EntryDialog.show(this) { refresh() }
        }, 20)
        col.addFull(Ui.button(this, "📥  دخّل الملاحظات من Claude") {
            startActivity(Intent(this, ImportActivity::class.java))
        })
        col.addFull(Ui.row(this).apply {
            addWeighted(Ui.button(this@MainActivity, "👥  الزبناء") { openList(ListActivity.MODE_CUSTOMERS) }, 0)
            addWeighted(Ui.button(this@MainActivity, "🚚  الفورنيسورات") { openList(ListActivity.MODE_SUPPLIERS) }, 0)
        })
        col.addFull(Ui.button(this, "📋  كل العمليات") { openList(ListActivity.MODE_ALL) })
        cloudCard = Ui.column(this, 14).apply { background = Ui.cardBackground(this@MainActivity) }
        col.addFull(cloudCard, 16)
        col.addFull(Ui.row(this).apply {
            addWeighted(Ui.button(this@MainActivity, "🤖  النص ديال Claude", Ui.DIM) { showClaudeText() }, 0)
            addWeighted(Ui.button(this@MainActivity, "💾  نسخة احتياطية", Ui.DIM) { exportBackup() }, 0)
        })
        col.addFull(Ui.text(this, "النسخة ${BuildConfigVersion.NAME}", 12f, Ui.DIM), 16)
    }

    private lateinit var periodStats: LinearLayout

    override fun onResume() {
        super.onResume()
        CloudBackup.onStatusChanged = { refreshCloud() }
        refresh()
        refreshCloud()
    }

    override fun onPause() {
        super.onPause()
        CloudBackup.onStatusChanged = null
    }

    private fun refreshCloud() {
        val st = CloudBackup.status(this)
        cloudCard.removeAllViews()
        cloudCard.addView(Ui.text(this, "☁️ الحفظ فـ Google Drive", 16f, bold = true))
        if (!st.linked) {
            cloudCard.addView(Ui.text(this,
                "مازال ما مربوطش. ربطو مرة وحدة وكل عملية غادي تتحفظ بوحدها فـ Drive ديال الجيميل ديالك، " +
                    "باش إلا ضاع ولا تبدّل التليفون ما تضيع حتى حاجة.", 13f, Ui.DIM))
            cloudCard.addFull(Ui.button(this, "🔗  ربط مع Google Drive", Ui.GREEN) { askLink() })
            return
        }
        val fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        val last = if (st.lastOk == 0L) "مازال" else java.time.Instant.ofEpochMilli(st.lastOk)
            .atZone(java.time.ZoneId.systemDefault()).format(fmt)
        cloudCard.addView(Ui.text(this, "الملف: ${st.fileName}", 13f, Ui.DIM))
        if (st.error != null) {
            cloudCard.addView(Ui.text(this, "⚠️ آخر حفظ ما دازش: ${st.error}\nتأكد من الأنترنيت ولا عاود الربط.", 13f, Ui.RED))
        }
        cloudCard.addView(Ui.text(this, "✅ آخر حفظ: $last", 13f, Ui.GREEN))
        cloudCard.addFull(Ui.row(this).apply {
            addWeighted(Ui.button(this@MainActivity, "⬆️  احفظ دابا") {
                CloudBackup.requestSave(this@MainActivity, 0)
                Toast.makeText(this@MainActivity, "كنحفظ…", Toast.LENGTH_SHORT).show()
            }, 0)
            addWeighted(Ui.button(this@MainActivity, "⚙️  خيارات", Ui.DIM) { cloudOptions() }, 0)
        })
    }

    private fun askLink() {
        AlertDialog.Builder(this)
            .setTitle("ربط مع Google Drive")
            .setMessage("فالصفحة لي غادي تحل، اختار «Drive» من القائمة (☰) ومن بعد الدوسي لي بغيتي.")
            .setPositiveButton("نسخة جديدة") { _, _ -> createCloudFile.launch("hisabati.txt") }
            .setNeutralButton("عندي نسخة قديمة (تليفون جديد)") { _, _ -> openCloudFile.launch(arrayOf("text/*", "application/*")) }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun cloudOptions() {
        AlertDialog.Builder(this)
            .setItems(arrayOf("📥 رجّع العمليات من الملف ديال Drive", "🔗 ربط مع ملف آخر", "✖️ فك الربط")) { _, which ->
                when (which) {
                    0 -> CloudBackup.linkedUri(this)?.let {
                        startActivity(Intent(this, ImportActivity::class.java).setAction(Intent.ACTION_VIEW).setData(it))
                    }
                    1 -> askLink()
                    2 -> AlertDialog.Builder(this)
                        .setMessage("نفك الربط؟ الملف لي فـ Drive كيبقى، غير ما بقاش كيتحدّث.")
                        .setPositiveButton("فك") { _, _ -> CloudBackup.unlink(this); refreshCloud() }
                        .setNegativeButton("لا", null)
                        .show()
                }
            }
            .show()
    }

    private fun openList(mode: String) =
        startActivity(Intent(this, ListActivity::class.java).putExtra(ListActivity.EXTRA_MODE, mode))

    private fun refresh() {
        val today = LocalDate.now()
        val from = when (period) {
            Period.TODAY -> today
            Period.MONTH -> today.withDayOfMonth(1)
            Period.YEAR -> today.withDayOfYear(1)
            Period.ALL -> null
        }
        val s = Ledger.summary(LedgerDb.get(this).all(), from, null)

        stats.removeAllViews()
        stats.addFull(Ui.statCard(this, "💵 الفلوس لي خاصها تكون فالصندوق", dh(s.cash),
            if (s.cash >= 0) Ui.GREEN else Ui.RED), 0)
        stats.addFull(Ui.row(this).apply {
            addWeighted(Ui.statCard(this@MainActivity, "الكريدي عند الزبناء", dh(s.customersOwe), Ui.ORANGE) {
                openList(ListActivity.MODE_CUSTOMERS)
            })
            addWeighted(Ui.statCard(this@MainActivity, "الكريدي لي عليا للفورنيسورات", dh(s.weOweSuppliers), Ui.RED) {
                openList(ListActivity.MODE_SUPPLIERS)
            })
        }, 4)

        periodStats.removeAllViews()
        periodStats.addFull(Ui.row(this).apply {
            addWeighted(Ui.statCard(this@MainActivity, "المبيعات", dh(s.sales), Ui.GREEN))
            addWeighted(Ui.statCard(this@MainActivity, "المشتريات", dh(s.purchases), Ui.BLUE))
        }, 4)
        periodStats.addFull(Ui.row(this).apply {
            addWeighted(Ui.statCard(this@MainActivity, "قبضت من الكريدي", dh(s.received), Ui.GREEN))
            addWeighted(Ui.statCard(this@MainActivity, "خلّصت للفورنيسورات", dh(s.paidOut), Ui.ORANGE))
        }, 0)
        periodStats.addFull(Ui.statCard(this, "المصاريف", dh(s.expenses), Ui.RED), 4)
    }

    private fun showClaudeText() {
        AlertDialog.Builder(this)
            .setTitle("عطي هاد النص لClaude مرة وحدة")
            .setMessage("نسخو ولصقو فClaude (ولا حطّو فـ Project instructions) باش يكتب ليك الملاحظات بالشكل لي كيفهمو التطبيق.\n\n" +
                NoteParser.CLAUDE_INSTRUCTIONS)
            .setPositiveButton("نسخ") { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Claude", NoteParser.CLAUDE_INSTRUCTIONS))
                Toast.makeText(this, "تنسخ ✅", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("سدّ", null)
            .show()
    }

    /** Saves every operation in the import format and opens the share sheet (Drive, WhatsApp, Gmail…). */
    private fun exportBackup() {
        val entries = LedgerDb.get(this).all().reversed()
        if (entries.isEmpty()) {
            Toast.makeText(this, "مازال ما كاين حتى عملية", Toast.LENGTH_SHORT).show(); return
        }
        val dir = File(cacheDir, "export").apply { mkdirs() }
        val file = File(dir, "hisabati-${LocalDate.now()}.txt")
        file.writeText(NoteParser.format(entries))
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, "فين بغيتي تحفظ النسخة؟"))
    }
}
