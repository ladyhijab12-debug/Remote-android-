package com.remote.ledger

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.remote.ledger.core.Ledger
import com.remote.ledger.core.Money
import com.remote.ledger.core.Party
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The statement of one customer or supplier as an A4 document, right to left. */
class StatementPdf(
    private val name: String,
    private val party: Party,
    private val lines: List<Ledger.StatementLine>,
    private val today: LocalDate = LocalDate.now(),
) {
    companion object {
        const val WIDTH = 595
        const val HEIGHT = 842
        private const val MARGIN = 36
        private const val BOTTOM = HEIGHT - 48
    }

    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Ui.TEXT }
    private val bold = TextPaint(body).apply { typeface = Typeface.DEFAULT_BOLD }
    private val big = TextPaint(bold).apply { textSize = 20f }
    private val white = TextPaint(bold).apply { color = Color.WHITE }

    /** Right to left: date, operation, amount, paid, balance. */
    private val widths = intArrayOf(75, 218, 80, 75, 75)

    private fun layout(s: String, p: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(s, 0, s.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .build()

    private fun Canvas.put(l: StaticLayout, x: Int, y: Int) { save(); translate(x.toFloat(), y.toFloat()); l.draw(this); restore() }

    private fun Canvas.row(cells: List<String>, y: Int, p: TextPaint, background: Int?): Int {
        val layouts = cells.mapIndexed { i, s -> layout(s, p, widths[i] - 8) }
        val h = layouts.maxOf { it.height } + 10
        if (background != null) {
            drawRect(MARGIN.toFloat(), y.toFloat(), (WIDTH - MARGIN).toFloat(), (y + h).toFloat(), Paint().apply { color = background })
        }
        var right = WIDTH - MARGIN
        layouts.forEachIndexed { i, l -> put(l, right - widths[i] + 4, y + 5); right -= widths[i] }
        return h
    }

    private fun cells(l: Ledger.StatementLine): List<String> {
        val e = l.entry
        val what = e.type.label + (if (e.note.isNotEmpty()) " — ${e.note}" else "") +
            (e.due?.let { "\nالأجل: ${it.format(fmt)}" } ?: "")
        return listOf(e.date.format(fmt), what, Money.format(e.amount),
            if (e.type.canBeCredit) Money.format(e.paid) else "", Money.format(l.runningBalance))
    }

    /** Draws everything; [page] gives the canvas of page n (from 1). Returns the number of pages. */
    fun draw(page: (Int) -> Canvas): Int {
        var n = 1
        var c = page(n).apply { drawColor(Color.WHITE) }
        val full = WIDTH - 2 * MARGIN
        var y = MARGIN
        for ((s, p) in listOf("كشف الحساب" to big, name to TextPaint(bold).apply { textSize = 15f },
            "التاريخ ديال الكشف: ${today.format(fmt)}" to body)) {
            val l = layout(s, p, full); c.put(l, MARGIN, y); y += l.height + 4
        }
        y += 10
        val head = listOf("التاريخ", "العملية", "المبلغ", "المدفوع", "الباقي")
        y += c.row(head, y, white, Ui.GREEN)
        lines.forEachIndexed { i, line ->
            val cells = cells(line)
            val h = cells.mapIndexed { k, s -> layout(s, body, widths[k] - 8).height }.max() + 10
            if (y + h > BOTTOM) {
                c = page(++n).apply { drawColor(Color.WHITE) }
                y = MARGIN
                y += c.row(head, y, white, Ui.GREEN)
            }
            y += c.row(cells, y, body, if (i % 2 == 1) Ui.BG else null)
        }
        val total = lines.lastOrNull()?.runningBalance ?: 0
        val end = layout(when {
            total == 0L -> "الحساب خالص"
            party == Party.CUSTOMER -> "الباقي عليك: ${Money.format(total)} درهم"
            else -> "الباقي ليك: ${Money.format(total)} درهم"
        }, TextPaint(bold).apply { textSize = 15f }, full)
        if (y + 14 + end.height > HEIGHT - 12) { c = page(++n).apply { drawColor(Color.WHITE) }; y = MARGIN }
        c.put(end, MARGIN, y + 14)
        return n
    }

    fun writeTo(file: File) {
        val doc = PdfDocument()
        var open: PdfDocument.Page? = null
        try {
            draw { n ->
                open?.let(doc::finishPage)
                doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, n).create()).also { open = it }.canvas
            }
            open?.let(doc::finishPage)
            file.outputStream().use(doc::writeTo)
        } finally {
            doc.close()
        }
    }
}
