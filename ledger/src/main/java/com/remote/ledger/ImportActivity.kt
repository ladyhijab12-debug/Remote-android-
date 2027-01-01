package com.remote.ledger

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import com.remote.ledger.Ui.addFull
import com.remote.ledger.Ui.addWeighted
import com.remote.ledger.Ui.dh
import com.remote.ledger.core.NoteParser
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Brings the notes written in Claude into the app: paste them, share them to the app
 * from the Claude app ("Share" → حساباتي), or open a .txt file. Shows what will be added
 * before adding it; lines already imported are skipped.
 */
class ImportActivity : SecureActivity() {

    private companion object { const val MAX_BYTES = 5 * 1024 * 1024 }

    private lateinit var input: EditText
    private lateinit var preview: LinearLayout
    private var parsed: NoteParser.Result? = null

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = Ui.scrollScreen(this)
        col.addView(Ui.title(this, "📥 دخّل الملاحظات"))
        col.addView(Ui.text(this,
            "قول لClaude «عطيني الملاحظات»، نسخ الجواب ديالو ولصقو هنا (ولا من تطبيق Claude: Share ← حساباتي). " +
                "السطور لي سبق دخلتيهم ما كيتعاودوش.", 14f, Ui.DIM))

        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 6
            maxLines = 14
            gravity = Gravity.TOP or Gravity.START
            hint = "09/12/2026 | بيع | أحمد | 1200 | 500 | 20 قرعة زيت"
            textSize = 14f
            background = Ui.cardBackground(this@ImportActivity)
            setPadding(24, 24, 24, 24)
        }
        col.addFull(input, 12)

        col.addFull(Ui.row(this).apply {
            addWeighted(Ui.button(this@ImportActivity, "📋 لصق", Ui.DIM) { pasteClipboard() }, 0)
            addWeighted(Ui.button(this@ImportActivity, "📄 ملف", Ui.DIM) { pickFile.launch(arrayOf("text/*", "application/*")) }, 0)
            addWeighted(Ui.button(this@ImportActivity, "🔍 شوف") { showPreview() }, 0)
        })

        preview = Ui.column(this, 0)
        col.addFull(preview, 12)

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                when {
                    !text.isNullOrBlank() -> { input.setText(text); showPreview() }
                    stream != null -> loadUri(stream)
                }
            }
            Intent.ACTION_VIEW -> intent.data?.let { loadUri(it) }
        }
    }

    private fun pasteClipboard() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (text.isNullOrBlank()) {
            Toast.makeText(this, "ما كاين والو فالنسخ", Toast.LENGTH_SHORT).show(); return
        }
        input.setText(text)
        showPreview()
    }

    private fun loadUri(uri: Uri) {
        try {
            // A "file:" address sent by another app could point inside this app's private folder.
            require(uri.scheme == "content") { "الملف ماشي من بلاصة مسموحة" }
            val bytes = contentResolver.openInputStream(uri)!!.use { s ->
                val out = java.io.ByteArrayOutputStream()
                val part = ByteArray(64 * 1024)
                while (true) {
                    val n = s.read(part)
                    if (n < 0) break
                    out.write(part, 0, n)
                    require(out.size() <= MAX_BYTES) { "الملف كبير بزاف" }
                }
                out.toByteArray()
            }
            val text = bytes.toString(Charsets.UTF_8)
            input.setText(text.removePrefix("﻿"))
            showPreview()
        } catch (e: Exception) {
            Toast.makeText(this, "ما قدرتش نقرا الملف: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showPreview() {
        val r = NoteParser.parse(input.text.toString(), LocalDate.now())
        parsed = r
        preview.removeAllViews()
        val fmt = DateTimeFormatter.ofPattern("dd/MM")

        if (r.lines.isEmpty() && r.errors.isEmpty()) {
            preview.addView(Ui.text(this, "ما لقيت حتى سطر بالشكل: التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة", 14f, Ui.RED))
            return
        }

        val existing = LedgerDb.get(this).knownKeys()
        val fresh = r.lines.filter { it.entry.importKey !in existing }
        val already = r.lines.size - fresh.size

        preview.addView(Ui.text(this, buildString {
            append("✅ ${fresh.size} عملية جديدة")
            if (already > 0) append("   •   ↩️ $already سبق دخلتيهم ولا مسحتيهم")
            if (r.errors.isNotEmpty()) append("   •   ⚠️ ${r.errors.size} سطر فيه مشكل")
        }, 15f, bold = true))

        if (fresh.isNotEmpty()) {
            preview.addFull(Ui.button(this, "سجّل ${fresh.size} عملية", Ui.GREEN) { doImport() }, 8)
        }

        for (err in r.errors) {
            preview.addFull(Ui.column(this, 10).apply {
                background = Ui.cardBackground(this@ImportActivity)
                addView(Ui.text(this@ImportActivity, "السطر ${err.lineNumber}: ${err.message}", 14f, Ui.RED, bold = true))
                addView(Ui.text(this@ImportActivity, err.text, 13f, Ui.DIM))
            }, 6)
        }

        for (line in fresh.take(300)) {
            val e = line.entry
            val credit = if (e.type.canBeCredit && e.paid < e.amount) "  (كريدي ${dh(e.amount - e.paid)})" else ""
            preview.addFull(Ui.column(this, 10).apply {
                background = Ui.cardBackground(this@ImportActivity)
                addView(Ui.text(this@ImportActivity,
                    "${e.date.format(fmt)}  ${e.type.label}  ${e.name}", 15f, Ui.typeColor(e.type), bold = true))
                addView(Ui.text(this@ImportActivity, dh(e.amount) + credit, 14f))
                if (e.note.isNotEmpty()) addView(Ui.text(this@ImportActivity, e.note, 13f, Ui.DIM))
            }, 6)
        }
        if (fresh.size > 300) preview.addFull(Ui.text(this, "… و ${fresh.size - 300} أخرى", 14f, Ui.DIM))
    }

    private fun doImport() {
        val r = parsed ?: return
        val go = {
            val (added, skipped) = LedgerDb.get(this).importBackup(r)
            Toast.makeText(this, "تزادو $added عملية" + if (skipped > 0) "، تخطّيت $skipped مكرّرين" else "",
                Toast.LENGTH_LONG).show()
            input.setText("")
            finish()
        }
        if (r.errors.isEmpty()) go()
        else AlertDialog.Builder(this)
            .setMessage("كاين ${r.errors.size} سطر فيه مشكل وما غاديش يتسجّلو. نكمّل بالباقي؟")
            .setPositiveButton("كمّل") { _, _ -> go() }
            .setNegativeButton("لا، نصلّح", null)
            .show()
    }
}
