package com.remote.ledger

import android.app.DatePickerDialog
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.remote.ledger.Ui.addFull
import com.remote.ledger.core.Entry
import com.remote.ledger.core.Money
import com.remote.ledger.core.NoteParser
import com.remote.ledger.core.Party
import com.remote.ledger.core.TxType
import com.remote.ledger.core.normalizeName
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Form to add an operation by hand, or to edit one ([existing]). */
object EntryDialog {
    private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun show(
        a: AppCompatActivity,
        existing: Entry? = null,
        presetType: TxType = TxType.SALE,
        presetName: String = "",
        onSaved: () -> Unit,
    ) {
        val db = LedgerDb.get(a)
        val all = db.all()
        var type = existing?.type ?: presetType
        var date = existing?.date ?: LocalDate.now()

        val col = Ui.column(a, 20)

        val group = MaterialButtonToggleGroup(a).apply { isSingleSelection = true; isSelectionRequired = true }
        val buttons = TxType.entries.associateWith { t ->
            MaterialButton(a, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId()
                text = t.label
                isAllCaps = false
                setPadding(0, 0, 0, 0)
                minWidth = 0
                group.addView(this, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        col.addFull(Ui.text(a, "نوع العملية", 13f, Ui.DIM), 0)
        col.addFull(group, 4)

        val nameLabel = Ui.text(a, "", 13f, Ui.DIM)
        val name = AutoCompleteTextView(a).apply {
            setSingleLine()
            threshold = 1
            setText(existing?.name ?: presetName)
        }
        col.addFull(nameLabel, 12); col.addFull(name, 0)

        val amount = EditText(a).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "المبلغ الكامل بالدرهم"
            existing?.let { setText(Money.plain(it.amount)) }
        }
        col.addFull(Ui.text(a, "المبلغ", 13f, Ui.DIM), 12); col.addFull(amount, 0)

        val paidLabel = Ui.text(a, "شحال تخلّص دابا؟ (خليه خاوي إلا تخلّص كامل، 0 إلا كريدي)", 13f, Ui.DIM)
        val paid = EditText(a).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "كامل"
            if (existing != null && existing.type.canBeCredit && existing.paid != existing.amount) {
                setText(Money.plain(existing.paid))
            }
        }
        col.addFull(paidLabel, 12); col.addFull(paid, 0)

        val dateView = Ui.text(a, "", 17f, Ui.BLUE).apply {
            setPadding(0, a.run { (8 * resources.displayMetrics.density).toInt() }, 0, 0)
            setOnClickListener {
                DatePickerDialog(a, { _, y, m, d ->
                    date = LocalDate.of(y, m + 1, d); text = "📅 ${date.format(dateFormat)}"
                }, date.year, date.monthValue - 1, date.dayOfMonth).show()
            }
            text = "📅 ${date.format(dateFormat)}"
        }
        col.addFull(Ui.text(a, "التاريخ (ضغط باش تبدّلو)", 13f, Ui.DIM), 12); col.addFull(dateView, 0)

        var due = existing?.due
        val dueLabel = Ui.text(a, "⏰ فوقاش خاصو يتخلّص الكريدي؟ (اختياري)", 13f, Ui.DIM)
        val dueView = Ui.text(a, "", 17f, Ui.BLUE).apply {
            setPadding(0, (8 * a.resources.displayMetrics.density).toInt(), 0, 0)
            fun show() { text = due?.let { "⏰ ${it.format(dateFormat)}" } ?: "⏰ بلا أجل — ضغط باش تختار" }
            setOnClickListener {
                val d = due ?: date.plusMonths(1)
                DatePickerDialog(a, { _, y, m, day -> due = LocalDate.of(y, m + 1, day); show() },
                    d.year, d.monthValue - 1, d.dayOfMonth).apply {
                    setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "بلا أجل") { _, _ -> due = null; show() }
                }.show()
            }
            show()
        }
        col.addFull(dueLabel, 12); col.addFull(dueView, 0)

        val note = EditText(a).apply {
            hint = "السلعة، الكمية، أي ملاحظة"
            setText(existing?.note ?: "")
        }
        col.addFull(Ui.text(a, "ملاحظة", 13f, Ui.DIM), 12); col.addFull(note, 0)

        fun applyType() {
            nameLabel.text = when (type.party) {
                Party.CUSTOMER -> "الزبون"
                Party.SUPPLIER -> "الفورنيسور"
                Party.NONE -> "نوع المصروف (كرا، ضو، نقل…)"
            }
            val names = all.filter { it.type.party == type.party }.map { it.name }.filter { it.isNotEmpty() }.distinct()
            name.setAdapter(ArrayAdapter(a, android.R.layout.simple_dropdown_item_1line, names))
            val credit = if (type.canBeCredit) View.VISIBLE else View.GONE
            paidLabel.visibility = credit; paid.visibility = credit
            dueLabel.visibility = credit; dueView.visibility = credit
        }
        group.check(buttons.getValue(type).id)
        group.addOnButtonCheckedListener { _, id, checked ->
            if (checked) { type = buttons.entries.first { it.value.id == id }.key; applyType() }
        }
        applyType()

        val dialog = AlertDialog.Builder(a)
            .setTitle(if (existing == null) "عملية جديدة" else "تعديل العملية")
            .setView(ScrollView(a).apply { addView(col) })
            .setPositiveButton("سجّل", null)
            .setNegativeButton("إلغاء", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val total = NoteParser.parseAmount(amount.text.toString())
                val paidText = paid.text.toString().trim()
                val paidValue = if (!type.canBeCredit || paidText.isEmpty()) total else NoteParser.parseAmount(paidText)
                val n = normalizeName(name.text.toString().replace('|', '/'))
                val error = when {
                    total == null || total <= 0 -> "كتب المبلغ"
                    paidValue == null || paidValue < 0 -> "المدفوع ماشي رقم"
                    paidValue > total -> "المدفوع كبر من المبلغ"
                    n.isEmpty() && type != TxType.EXPENSE && !(type.canBeCredit && paidValue == total) ->
                        "كتب السمية"
                    else -> null
                }
                if (error != null) {
                    Toast.makeText(a, error, Toast.LENGTH_SHORT).show(); return@setOnClickListener
                }
                val finalName = n.ifEmpty {
                    when (type) {
                        TxType.SALE -> "زبون عابر"; TxType.PURCHASE -> "فورنيسور عابر"; else -> ""
                    }
                }
                val e = Entry(
                    id = existing?.id ?: 0, date = date, type = type, name = finalName,
                    amount = total!!, paid = paidValue!!,
                    note = note.text.toString().trim().replace('\n', ' ').replace('|', '/'),
                    due = due.takeIf { type.canBeCredit && paidValue < total },
                )
                if (existing == null) db.add(e) else db.update(e)
                dialog.dismiss()
                onSaved()
            }
        }
        dialog.show()
    }
}
