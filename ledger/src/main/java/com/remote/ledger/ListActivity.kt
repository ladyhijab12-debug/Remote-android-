package com.remote.ledger

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.remote.ledger.Ui.addFull
import com.remote.ledger.Ui.addWeighted
import com.remote.ledger.Ui.dh
import com.remote.ledger.Ui.dp
import com.remote.ledger.core.Entry
import com.remote.ledger.core.Ledger
import com.remote.ledger.core.Party
import com.remote.ledger.core.TxType
import com.remote.ledger.core.normalizeName
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * One screen, six uses:
 * - customers / suppliers with what each one owes,
 * - every operation,
 * - the statement of one customer or supplier,
 * - customers who are late, and the trash.
 */
class ListActivity : SecureActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_NAME = "name"
        const val EXTRA_PARTY = "party"
        const val MODE_CUSTOMERS = "customers"
        const val MODE_SUPPLIERS = "suppliers"
        const val MODE_ALL = "all"
        const val MODE_CONTACT = "contact"
        const val MODE_LATE = "late"
        const val MODE_TRASH = "trash"
    }

    /** A row is either a customer/supplier or an operation (with the balance after it, in a statement). */
    private sealed class Row {
        data class Contact(val b: Ledger.Balance) : Row()
        data class Late(val o: Ledger.Overdue) : Row()
        data class Op(val e: Entry, val running: Long?) : Row()
    }

    private val db by lazy { LedgerDb.get(this) }
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private lateinit var mode: String
    private var name = ""
    private var party = Party.CUSTOMER
    private var rows: List<Row> = emptyList()
    private var query = ""
    private lateinit var header: LinearLayout
    private val adapter = RowAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_ALL
        name = intent.getStringExtra(EXTRA_NAME) ?: ""
        party = when (mode) {
            MODE_SUPPLIERS -> Party.SUPPLIER
            MODE_CONTACT -> Party.valueOf(intent.getStringExtra(EXTRA_PARTY) ?: Party.CUSTOMER.name)
            else -> Party.CUSTOMER
        }

        val root = Ui.column(this).apply { setBackgroundColor(Ui.BG) }
        root.addView(Ui.title(this, when (mode) {
            MODE_CUSTOMERS -> "👥 الزبناء"
            MODE_SUPPLIERS -> "🚚 الفورنيسورات"
            MODE_CONTACT -> name
            MODE_LATE -> "⏰ فات الأجل ديالهم"
            MODE_TRASH -> "🗑️ السلة"
            else -> "📋 كل العمليات"
        }))
        header = Ui.column(this, 0)
        root.addFull(header, 0)

        if (mode != MODE_CONTACT && mode != MODE_LATE) {
            root.addFull(EditText(this).apply {
                hint = "🔍 قلّب بالسمية ولا الملاحظة"
                setSingleLine()
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) { query = s.toString().trim(); refresh() }
                })
            }, 0)
        }

        val list = ListView(this).apply {
            adapter = this@ListActivity.adapter
            divider = null
            setOnItemClickListener { _, _, pos, _ -> onClick(rows[pos]) }
            setOnItemLongClickListener { _, _, pos, _ -> onLongClick(rows[pos]); true }
        }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val all = db.all()
        header.removeAllViews()
        rows = when (mode) {
            MODE_CUSTOMERS, MODE_SUPPLIERS -> {
                val balances = Ledger.balances(all, party)
                val total = balances.sumOf { it.balance }
                header.addFull(Ui.statCard(this,
                    if (party == Party.CUSTOMER) "مجموع الكريدي عند ${balances.count { it.balance != 0L }} زبون"
                    else "مجموع لي عليا لـ ${balances.count { it.balance != 0L }} فورنيسور",
                    dh(total), if (party == Party.CUSTOMER) Ui.ORANGE else Ui.RED), 0)
                header.addFull(Ui.button(this, if (party == Party.CUSTOMER) "➕ بيع جديد" else "➕ شراء جديد", Ui.GREEN) {
                    EntryDialog.show(this, presetType = if (party == Party.CUSTOMER) TxType.SALE else TxType.PURCHASE) { refresh() }
                })
                balances.filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }.map { Row.Contact(it) }
            }
            MODE_CONTACT -> {
                val lines = Ledger.statement(all, name, party)
                val balance = lines.lastOrNull()?.runningBalance ?: 0
                header.addFull(Ui.statCard(this,
                    if (party == Party.CUSTOMER) "الباقي عندو" else "الباقي عليا ليه",
                    dh(balance), if (balance == 0L) Ui.GREEN else if (party == Party.CUSTOMER) Ui.ORANGE else Ui.RED), 0)
                val payType = if (party == Party.CUSTOMER) TxType.RECEIPT else TxType.PAYMENT
                val opType = if (party == Party.CUSTOMER) TxType.SALE else TxType.PURCHASE
                header.addFull(Ui.row(this).apply {
                    addWeighted(Ui.button(this@ListActivity,
                        if (party == Party.CUSTOMER) "💰 خلّصني" else "💰 خلّصتو", Ui.GREEN) {
                        EntryDialog.show(this@ListActivity, presetType = payType, presetName = name) { refresh() }
                    }, 0)
                    addWeighted(Ui.button(this@ListActivity, "➕ ${opType.label}") {
                        EntryDialog.show(this@ListActivity, presetType = opType, presetName = name) { refresh() }
                    }, 0)
                    addWeighted(Ui.button(this@ListActivity, "📤 شارك", Ui.DIM) { shareStatement(lines) }, 0)
                })
                if (party == Party.CUSTOMER && balance > 0) {
                    header.addFull(Ui.button(this, "🔔 ذكّرو فواتساب", Ui.ORANGE) {
                        remind(balance, Ledger.overdue(all, party, LocalDate.now()).find { it.name == name })
                    }, 4)
                }
                lines.reversed().map { Row.Op(it.entry, it.runningBalance) }
            }
            MODE_LATE -> {
                val late = Ledger.overdue(all, Party.CUSTOMER, LocalDate.now())
                header.addFull(Ui.statCard(this, "المجموع لي فات الأجل ديالو", dh(late.sumOf { it.amount }), Ui.RED), 0)
                late.map { Row.Late(it) }
            }
            else -> (if (mode == MODE_TRASH) db.trashed() else all).filter {
                query.isEmpty() || it.name.contains(query, true) || it.note.contains(query, true) ||
                    it.type.label.contains(query)
            }.map { Row.Op(it, null) }
        }
        if (rows.isEmpty()) {
            header.addFull(Ui.text(this, "ما كاين والو هنا مازال.", 15f, Ui.DIM), 16)
        }
        adapter.notifyDataSetChanged()
    }

    private fun openContact(name: String, party: Party) = startActivity(Intent(this, ListActivity::class.java)
        .putExtra(EXTRA_MODE, MODE_CONTACT)
        .putExtra(EXTRA_NAME, name)
        .putExtra(EXTRA_PARTY, party.name))

    private fun shareStatement(lines: List<Ledger.StatementLine>) {
        AlertDialog.Builder(this)
            .setTitle("صيفط الكشف")
            .setItems(arrayOf("📄 PDF", "💬 نص")) { _, which ->
                if (which == 0) {
                    try {
                        val file = Share.newFile(this, "kachf-${LocalDate.now()}.pdf")
                        StatementPdf(name, party, lines).writeTo(file)
                        Share.file(this, file, "application/pdf", "صيفط الكشف")
                    } catch (e: java.io.IOException) {
                        Toast.makeText(this, "ما قدرتش نصاوب الملف: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                } else startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, Ledger.statementText(name, party, lines)), "صيفط الكشف"))
            }
            .show()
    }

    /** Shows the message first, so it can be changed before it goes to WhatsApp. */
    private fun remind(balance: Long, late: Ledger.Overdue?) {
        val input = EditText(this).apply { setText(Ledger.reminderText(name, balance, late)) }
        AlertDialog.Builder(this)
            .setTitle("🔔 تذكير")
            .setView(input)
            .setPositiveButton("واتساب") { _, _ -> Share.whatsApp(this, input.text.toString()) }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun askRestore(e: Entry) {
        AlertDialog.Builder(this)
            .setMessage("نرجعو هاد العملية للحسابات؟\n${e.type.label} — ${e.name} — ${dh(e.amount)}")
            .setPositiveButton("رجّع") { _, _ -> db.restore(e.id); refresh() }
            .setNegativeButton("لا", null)
            .show()
    }

    private fun onClick(row: Row) {
        when (row) {
            is Row.Contact -> openContact(row.b.name, row.b.party)
            is Row.Late -> openContact(row.o.name, Party.CUSTOMER)
            is Row.Op -> if (mode == MODE_TRASH) askRestore(row.e) else EntryDialog.show(this, existing = row.e) { refresh() }
        }
    }

    private fun onLongClick(row: Row) {
        when (row) {
            is Row.Contact -> renameContact(row.b)
            is Row.Late -> onClick(row)
            is Row.Op -> if (mode == MODE_TRASH) askRestore(row.e) else AlertDialog.Builder(this)
                .setMessage("نمسح هاد العملية؟ غادي تبقى فالسلة وتقدر ترجعها.\n${row.e.type.label} — ${row.e.name} — ${dh(row.e.amount)}")
                .setPositiveButton("مسح") { _, _ -> db.delete(row.e.id); refresh() }
                .setNegativeButton("لا", null)
                .show()
        }
    }

    /** Fixes a name written two ways; giving an existing name merges the two accounts. */
    private fun renameContact(b: Ledger.Balance) {
        val input = EditText(this).apply { setText(b.name); setSingleLine() }
        AlertDialog.Builder(this)
            .setTitle("بدّل السمية")
            .setMessage("إلا كتبتي سمية كاينة، الحسابين غادي يتجمعو.")
            .setView(input)
            .setPositiveButton("بدّل") { _, _ ->
                val to = normalizeName(input.text.toString())
                if (to.isEmpty() || to == b.name) return@setPositiveButton
                db.rename(b.name, to, TxType.entries.filter { it.party == b.party })
                Toast.makeText(this, "تبدّلت ✅", Toast.LENGTH_SHORT).show()
                refresh()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val ctx = this@ListActivity
            val card = Ui.column(ctx, 12).apply { background = Ui.cardBackground(ctx) }
            when (val row = rows[position]) {
                is Row.Contact -> {
                    val b = row.b
                    card.addView(Ui.row(ctx).apply {
                        addWeighted(Ui.text(ctx, b.name, 17f, bold = true), 0)
                        addView(Ui.text(ctx, dh(b.balance), 17f,
                            when {
                                b.balance == 0L -> Ui.GREEN
                                b.balance < 0 -> Ui.BLUE
                                party == Party.CUSTOMER -> Ui.ORANGE
                                else -> Ui.RED
                            }, bold = true))
                    })
                    card.addView(Ui.text(ctx, "${b.count} عملية • آخر وحدة ${b.lastDate.format(fmt)}" +
                        if (b.balance < 0) " • عندو الفلوس عندك (خلّص كثر)" else "", 13f, Ui.DIM))
                }
                is Row.Late -> {
                    card.addView(Ui.row(ctx).apply {
                        addWeighted(Ui.text(ctx, row.o.name, 17f, bold = true), 0)
                        addView(Ui.text(ctx, dh(row.o.amount), 17f, Ui.RED, bold = true))
                    })
                    card.addView(Ui.text(ctx, "الأجل كان ${row.o.oldestDue.format(fmt)} • تعطّل ${row.o.daysLate} يوم", 13f, Ui.DIM))
                }
                is Row.Op -> {
                    val e = row.e
                    card.addView(Ui.row(ctx).apply {
                        addWeighted(Ui.text(ctx,
                            "${e.type.label}" + if (mode != MODE_CONTACT && e.name.isNotEmpty()) " — ${e.name}" else "",
                            16f, Ui.typeColor(e.type), bold = true), 0)
                        addView(Ui.text(ctx, dh(e.amount), 16f, bold = true))
                    })
                    val parts = mutableListOf(e.date.format(fmt))
                    if (e.type.canBeCredit && e.paid < e.amount) {
                        parts += if (e.paid == 0L) "كريدي كامل" else "تخلّص ${dh(e.paid)}"
                    }
                    if (e.due != null) parts += "⏰ ${e.due.format(fmt)}"
                    if (row.running != null) parts += "الباقي ${dh(row.running)}"
                    card.addView(Ui.text(ctx, parts.joinToString(" • "), 13f, Ui.DIM))
                    if (e.note.isNotEmpty()) card.addView(Ui.text(ctx, e.note, 14f))
                }
            }
            return LinearLayout(ctx).apply {
                setPadding(0, ctx.dp(4), 0, ctx.dp(4))
                addView(card, LinearLayout.LayoutParams(-1, -2))
            }
        }
    }
}
