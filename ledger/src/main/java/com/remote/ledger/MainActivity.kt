package com.remote.ledger

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.remote.ledger.Ui.addFull
import com.remote.ledger.Ui.addWeighted
import com.remote.ledger.Ui.dh
import com.remote.ledger.core.Ledger
import com.remote.ledger.core.NoteParser
import com.remote.ledger.core.Party
import java.time.LocalDate

/** Home: where the money is, and the buttons to everything else. */
class MainActivity : SecureActivity() {

    private enum class Period(val label: String) { TODAY("اليوم"), MONTH("هاد الشهر"), YEAR("هاد العام"), ALL("الكل") }

    private var period = Period.MONTH
    private lateinit var stats: LinearLayout
    private lateinit var cloudCard: LinearLayout

    /** New backup file (the user picks Google Drive in the file picker). */
    private val createCloudFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            CloudBackup.link(this, uri, existing = false)
            CloudBackup.requestSave(this, 0)
            Toast.makeText(this, "تربط ✅ دابا كل تبديل كيتحفظ فـ Drive", Toast.LENGTH_LONG).show()
            refreshCloud()
        }
    }

    /** Existing backup (new phone): link to it and bring its operations back. */
    private val openCloudFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            CloudBackup.link(this, uri, existing = true)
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
        col.addFull(Ui.row(this).apply {
            addWeighted(Ui.button(this@MainActivity, "🗑️  السلة", Ui.DIM) { openList(ListActivity.MODE_TRASH) }, 0)
            addWeighted(Ui.button(this@MainActivity, "🗓️  نسخ الأيام", Ui.DIM) { showSnapshots() }, 0)
            addWeighted(Ui.button(this@MainActivity, "🔒  الحماية", Ui.DIM) { showProtection() }, 0)
        })
        col.addFull(Ui.text(this, "النسخة ${BuildConfigVersion.NAME}", 12f, Ui.DIM), 16)
    }

    private lateinit var periodStats: LinearLayout

    /** Google's screen to choose the account and allow Drive access. */
    private val googleAuth = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        try {
            val r = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(res.data)
            onGoogleAuthorized(r.accessToken)
        } catch (e: ApiException) {
            showGoogleError(e)
        }
    }

    override fun onResume() {
        super.onResume()
        CloudBackup.onStatusChanged = { refreshCloud() }
        DriveSync.onSynced = { added ->
            if (added > 0) Toast.makeText(this, "📥 تزادو $added عملية من Claude", Toast.LENGTH_LONG).show()
            refresh(); refreshCloud()
        }
        refresh()
        refreshCloud()
        try {
            Snapshots.takeDaily(this)
        } catch (e: java.io.IOException) {
            Toast.makeText(this, "ما قدرتش نحفظ نسخة اليوم: ${e.message}", Toast.LENGTH_LONG).show()
        }
        DriveSync.requestSync(this, 0)   // fetch new notes from Claude each time the app opens
    }

    override fun onPause() {
        super.onPause()
        CloudBackup.onStatusChanged = null
        DriveSync.onSynced = null
    }

    private fun signInWithGoogle() {
        Identity.getAuthorizationClient(this).authorize(GoogleDrive.request(null))
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    googleAuth.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    onGoogleAuthorized(r.accessToken)
                }
            }
            .addOnFailureListener { showGoogleError(it) }
    }

    private fun onGoogleAuthorized(token: String?) {
        if (token == null) {
            Toast.makeText(this, "ما تعطاتش الصلاحية ديال Drive", Toast.LENGTH_LONG).show(); return
        }
        Toast.makeText(this, "كنربط الحساب…", Toast.LENGTH_SHORT).show()
        DriveSync.signedIn(this, token)
    }

    private fun showGoogleError(e: Exception) {
        val code = (e as? ApiException)?.statusCode
        val msg = when (code) {
            10 -> "التطبيق مازال ما مسجّلش عند Google (Google Cloud). كمّل الخطوات لي عطاك Claude ومن بعد عاود."
            12501, 16 -> "تلغى الدخول."
            7 -> "ما كاينش الأنترنيت."
            else -> e.message ?: "وقع مشكل"
        }
        AlertDialog.Builder(this).setTitle("الدخول بحساب Google").setMessage(msg).setPositiveButton("واخا", null).show()
    }

    private fun refreshCloud() {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        fun time(ms: Long) = if (ms == 0L) "مازال" else
            java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).format(fmt)

        cloudCard.removeAllViews()
        val g = DriveSync.status(this)
        if (g.email != null) {
            cloudCard.addView(Ui.text(this, "👤 حساب Google", 16f, bold = true))
            cloudCard.addView(Ui.text(this, g.email, 15f, Ui.BLUE, bold = true))
            cloudCard.addView(Ui.text(this,
                "كلشي كيتحفظ بوحدو فـ Drive، والعمليات لي كيصيفطهم Claude فالدوسي «${DriveSync.CLAUDE_FOLDER}» كيدخلو بوحدهم.",
                13f, Ui.DIM))
            if (g.error != null) cloudCard.addView(Ui.text(this, "⚠️ ${g.error}", 13f, Ui.RED))
            cloudCard.addView(Ui.text(this, "✅ آخر مزامنة: ${time(g.lastOk)}", 13f, Ui.GREEN))
            cloudCard.addFull(Ui.row(this).apply {
                addWeighted(Ui.button(this@MainActivity, "🔄  زامن دابا") {
                    DriveSync.requestSync(this@MainActivity, 0)
                    Toast.makeText(this@MainActivity, "كنزامن…", Toast.LENGTH_SHORT).show()
                }, 0)
                addWeighted(Ui.button(this@MainActivity, "🚪  خروج", Ui.DIM) {
                    AlertDialog.Builder(this@MainActivity)
                        .setMessage("نخرج من ${g.email}؟ العمليات كيبقاو فالتليفون وفـ Drive.")
                        .setPositiveButton("خروج") { _, _ -> DriveSync.signOut(this@MainActivity); refreshCloud() }
                        .setNeutralButton("بدّل الحساب") { _, _ -> DriveSync.signOut(this@MainActivity); signInWithGoogle() }
                        .setNegativeButton("لا", null)
                        .show()
                }, 0)
            })
            if (g.error?.contains("Google") == true) {
                cloudCard.addFull(Ui.button(this, "🔑  دخل عاود", Ui.ORANGE) { signInWithGoogle() })
            }
            return
        }

        cloudCard.addView(Ui.text(this, "👤 حساب Google", 16f, bold = true))
        cloudCard.addView(Ui.text(this,
            "دخل بالجيميل ديالك مرة وحدة: كلشي كيتحفظ فـ Drive بوحدو، والعمليات لي كنصيفطهم ليك من Claude كيدخلو للتطبيق بوحدهم.",
            13f, Ui.DIM))
        cloudCard.addFull(Ui.button(this, "🔐  دخول بحساب Google", Ui.GREEN) { signInWithGoogle() })

        val st = CloudBackup.status(this)
        if (st.linked) {
            cloudCard.addFull(Ui.text(this, "مربوط دابا بالملف: ${st.fileName} • آخر حفظ: ${time(st.lastOk)}", 12f, Ui.DIM), 10)
            if (st.error != null) cloudCard.addView(Ui.text(this, "⚠️ ${st.error}", 12f, Ui.RED))
        }
        cloudCard.addFull(Ui.text(this, if (st.linked) "⚙️ خيارات الملف" else "ولا: ربط بملف فـ Drive بلا دخول", 13f, Ui.BLUE).apply {
            setPadding(0, 8, 0, 8)
            setOnClickListener { if (st.linked) cloudOptions() else askLink() }
        }, 6)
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
        val all = LedgerDb.get(this).all()
        val s = Ledger.summary(all, from, null)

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

        val late = Ledger.overdue(all, Party.CUSTOMER, today)
        if (late.isNotEmpty()) {
            stats.addFull(Ui.statCard(this, "⏰ فات الأجل ديالو (${late.size} زبون)", dh(late.sumOf { it.amount }), Ui.RED) {
                openList(ListActivity.MODE_LATE)
            }, 4)
        }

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
        val file = Share.newFile(this, "hisabati-${LocalDate.now()}.txt")
        file.writeText(LedgerDb.get(this).backupText())
        Share.file(this, file, "text/plain", "فين بغيتي تحفظ النسخة؟")
    }

    private fun showProtection() {
        if (!AppLock.phoneHasLock(this)) {
            AlertDialog.Builder(this).setTitle("🔒 الحماية")
                .setMessage("التليفون ما فيهش قفل. دير كود ولا بصمة فـ Settings ديال التليفون، والتطبيق غادي يتسد بيهم بوحدو.")
                .setPositiveButton("واخا", null).show()
            return
        }
        val values = booleanArrayOf(AppLock.isOn(this), AppLock.hidesScreen(this))
        AlertDialog.Builder(this)
            .setTitle("🔒 الحماية")
            .setMultiChoiceItems(arrayOf("سد التطبيق بالبصمة ولا الكود", "خبي الحسابات من تصاور الشاشة"), values) { _, i, on ->
                if (i == 0) AppLock.setOn(this, on) else { AppLock.setHidesScreen(this, on); applyScreenHiding() }
            }
            .setPositiveButton("واخا", null)
            .show()
    }

    /** The daily copies kept in the phone; choosing one shows what it would add before adding it. */
    private fun showSnapshots() {
        val files = Snapshots.list(this)
        if (files.isEmpty()) {
            Toast.makeText(this, "مازال ما كاينة حتى نسخة", Toast.LENGTH_SHORT).show(); return
        }
        AlertDialog.Builder(this)
            .setTitle("🗓️ نسخ الأيام لي فاتو")
            .setItems(files.map { it.name.removePrefix("hisabati-").removeSuffix(".txt") }.toTypedArray()) { _, i ->
                startActivity(Intent(this, ImportActivity::class.java).setAction(Intent.ACTION_VIEW)
                    .setData(FileProvider.getUriForFile(this, "$packageName.files", files[i])))
            }
            .show()
    }
}
