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
import androidx.appcompat.app.AppCompatActivity
import com.remote.ledger.Ui.addFull
import com.remote.ledger.Ui.addWeighted
import com.remote.ledger.Ui.dh
import com.remote.ledger.Ui.dp
import com.remote.ledger.core.Entry
import com.remote.ledger.core.Ledger
import com.remote.ledger.core.Party
import com.remote.ledger.core.TxType
import com.remote.ledger.core.normalizeName
import java.time.format.DateTimeFormatter

/**
 * One screen, four uses:
 * - customers / suppliers with what each one owes,
 * - every operation,
 * - the statement of one customer or supplier.
 */
class ListActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_NAME = "name"
        const val EXTRA_PARTY = "party"
        const val MODE_CUSTOMERS = "customers"
        const val MODE_SUPPLIERS = "suppliers"
        const val MODE_ALL = "all"
        const val MODE_CONTACT = "contact"
    }

    /** A row is either a customer/supplier or an operation (with the balance after it, in a statement). */
    private sealed class Row {
        data class Contact(val b: Ledger.Balance) : Row()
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
            else -> "📋 كل العمليات"
        }))
        header = Ui.column(this, 0)
        root.addFull(header, 0)

        if (mode != MODE_CONTACT) {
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
                    addWeighted(Ui.button(this@ListActivity, "📤 شارك", Ui.DIM) {
                        val text = Ledger.statementText(name, party, lines)
                        startActivity(Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                            "صيفط الكشف"))
                    }, 0)
                })
                lines.reversed().map { Row.Op(it.entry, it.runningBalance) }
            }
            else -> all.filter {
                query.isEmpty() || it.name.contains(query, true) || it.note.contains(query, true) ||
                    it.type.label.contains(query)
            }.map { Row.Op(it, null) }
        }
        if (rows.isEmpty()) {
            header.addFull(Ui.text(this, "ما كاين والو هنا مازال.", 15f, Ui.DIM), 16)
        }
        adapter.notifyDataSetChanged()
    }

    private fun onClick(row: Row) {
        when (row) {
            is Row.Contact -> startActivity(Intent(this, ListActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_CONTACT)
                .putExtra(EXTRA_NAME, row.b.name)
                .putExtra(EXTRA_PARTY, row.b.party.name))
            is Row.Op -> EntryDialog.show(this, existing = row.e) { refresh() }
        }
    }

    private fun onLongClick(row: Row) {
        when (row) {
            is Row.Contact -> renameContact(row.b)
            is Row.Op -> AlertDialog.Builder(this)
                .setMessage("نمسح هاد العملية؟\n${row.e.type.label} — ${row.e.name} — ${dh(row.e.amount)}")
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
