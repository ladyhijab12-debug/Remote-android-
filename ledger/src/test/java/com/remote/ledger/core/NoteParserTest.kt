package com.remote.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NoteParserTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test
    fun parsesPipeLinesWithHeaderAndDefaults() {
        val text = """
            التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة
            09/12/2026 | بيع | أحمد البقال | 1200 | 500 | 20 قرعة زيت
            09/12/2026 | شراء | شركة النور | 8 000 | كريدي | 4 صناديق
            | قبض | أحمد  البقال | 300 | |
            10/12 | مصروف | كرا المحل | 2500,50 درهم | |
            اليوم | بيع | | 50 | |
        """.trimIndent()
        val r = NoteParser.parse(text, today)
        assertEquals(r.errors.toString(), 0, r.errors.size)
        val e = r.entries
        assertEquals(5, e.size)

        assertEquals(Entry(date = today, type = TxType.SALE, name = "أحمد البقال", amount = 120000, paid = 50000,
            note = "20 قرعة زيت", importKey = e[0].importKey), e[0])
        assertEquals(TxType.PURCHASE, e[1].type); assertEquals(800000, e[1].amount); assertEquals(0, e[1].paid)
        assertEquals(TxType.RECEIPT, e[2].type); assertEquals("أحمد البقال", e[2].name); assertEquals(today, e[2].date)
        assertEquals(LocalDate.of(2026, 12, 10), e[3].date); assertEquals(250050, e[3].amount)
        assertEquals("زبون عابر", e[4].name); assertEquals(5000, e[4].paid)
    }

    @Test
    fun parsesMarkdownTableAndArabicDigits() {
        val text = """
            | التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة |
            |---|---|---|---|---|---|
            | 2026-12-08 | Vente | Karim | ١٥٠٠ | ٥٠٠ | |
            | 2026-12-08 | دفع | شركة النور | 1,500.25 | | شيك |
        """.trimIndent()
        val r = NoteParser.parse(text, today)
        assertEquals(r.errors.toString(), 0, r.errors.size)
        assertEquals(150000, r.entries[0].amount)
        assertEquals(50000, r.entries[0].paid)
        assertEquals(150025, r.entries[1].amount)
        assertEquals(150025, r.entries[1].paid)
        assertEquals("شيك", r.entries[1].note)
    }

    @Test
    fun reportsBadLinesAndIgnoresFreeText() {
        val text = """
            هادي هي الملاحظات ديالك:
            09/12/2026 | بدل | أحمد | 100
            09/12/2026 | بيع | أحمد | زوج
            09/12/2026 | بيع | | 100 | كريدي
            09/12/2026 | بيع | أحمد | 100 | 200
            32/13/2026 | بيع | أحمد | 100
        """.trimIndent()
        val r = NoteParser.parse(text, today)
        assertEquals(0, r.entries.size)
        assertEquals(listOf(2, 3, 4, 5, 6), r.errors.map { it.lineNumber })
    }

    @Test
    fun sameNoteImportedTwiceGivesSameKeys() {
        val text = "09/12/2026 | بيع | أحمد | 100 | |\n09/12/2026 | بيع | أحمد | 100 | |"
        val a = NoteParser.parse(text, today).entries.map { it.importKey }
        val b = NoteParser.parse(text.replace(" | ", "|"), today).entries.map { it.importKey }
        assertEquals(a, b)
        assertNotEquals(a[0], a[1]) // two identical sales the same day are two sales
    }

    @Test
    fun exportCanBeImportedBack() {
        val entries = listOf(
            Entry(date = today, type = TxType.SALE, name = "أحمد", amount = 150050, paid = 10000, note = "زيت"),
            Entry(date = today, type = TxType.PAYMENT, name = "النور", amount = 30000, paid = 30000),
            Entry(date = today, type = TxType.EXPENSE, name = "", amount = 1000, paid = 1000),
        )
        val back = NoteParser.parse(NoteParser.format(entries), today)
        assertEquals(back.errors.toString(), 0, back.errors.size)
        assertEquals(entries, back.entries.map { it.copy(importKey = null) })
    }

    @Test
    fun amounts() {
        assertEquals(150000L, NoteParser.parseAmount("1 500 DH"))
        assertEquals(150000L, NoteParser.parseAmount("1.500"))
        assertEquals(150L, NoteParser.parseAmount("1,5"))
        assertEquals(null, NoteParser.parseAmount("زوج"))
        assertEquals("\u20661 500,50\u2069", Money.format(150050))
        assertEquals("\u2066-8 880\u2069", Money.format(-888000))
        assertEquals(888000L, NoteParser.parseAmount(Money.format(888000))) // a copied amount reads back
        assertEquals("1500.5", Money.plain(150050))
    }

    @Test
    fun ledgerBalances() {
        val e = NoteParser.parse(
            """
            01/12/2026 | بيع | أحمد | 1000 | 400
            02/12/2026 | قبض | أحمد | 200
            03/12/2026 | شراء | النور | 5000 | كريدي
            04/12/2026 | دفع | النور | 1000
            05/12/2026 | مصروف | ضو | 100
            """.trimIndent(), today
        ).entries
        val s = Ledger.summary(e, null, null)
        assertEquals(40000 + 20000 - 100000 - 10000L, s.cash)
        assertEquals(40000L, s.customersOwe)
        assertEquals(400000L, s.weOweSuppliers)
        val st = Ledger.statement(e, "أحمد", Party.CUSTOMER)
        assertEquals(listOf(60000L, 40000L), st.map { it.runningBalance })
        assertTrue(Ledger.statementText("أحمد", Party.CUSTOMER, st).endsWith("الباقي عليك: \u2066400\u2069 درهم"))
        assertEquals(listOf("النور"), Ledger.balances(e, Party.SUPPLIER).map { it.name })
        assertEquals(today, NoteParser.parse("بيع | أحمد | 100", today).entries.single().date)
    }
}
