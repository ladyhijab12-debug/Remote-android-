package com.remote.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CreditTest {
    private val today = LocalDate.of(2027, 1, 10)

    private fun sale(day: Int, amount: Long, due: LocalDate?, name: String = "أحمد", id: Long = day.toLong()) =
        Entry(id = id, date = LocalDate.of(2027, 1, day), type = TxType.SALE, name = name, amount = amount, paid = 0, due = due)

    private fun receipt(day: Int, amount: Long) =
        Entry(id = 100, date = LocalDate.of(2027, 1, day), type = TxType.RECEIPT, name = "أحمد", amount = amount, paid = amount)

    @Test
    fun dueDateIsWrittenAndReadBack() {
        val e = sale(1, 50000, LocalDate.of(2027, 2, 1)).copy(id = 0, note = "زيت")
        val back = NoteParser.parse(NoteParser.format(listOf(e)), today)
        assertEquals(listOf(e), back.entries.map { it.copy(importKey = null) })
        val noNote = e.copy(note = "")
        assertEquals(listOf(noNote), NoteParser.parse(NoteParser.format(listOf(noNote)), today).entries.map { it.copy(importKey = null) })
    }

    @Test
    fun dueDateDoesNotChangeTheKey() {
        val e = sale(1, 50000, null)
        assertEquals(NoteParser.keyOf(e), NoteParser.keyOf(e.copy(due = today)))
    }

    @Test
    fun badDueDateIsAnErrorNotALostDate() {
        assertEquals(1, NoteParser.parse("01/01/2027 | بيع | أحمد | 100 | كريدي | | أجل:غدا", today).errors.size)
    }

    @Test
    fun paymentsSettleTheOldestCreditFirst() {
        val all = listOf(
            sale(1, 10000, LocalDate.of(2027, 1, 5)),
            sale(2, 20000, LocalDate.of(2027, 1, 6)),
            sale(3, 40000, LocalDate.of(2027, 3, 1)), // not late yet
            receipt(4, 15000),
        )
        val late = Ledger.overdue(all, Party.CUSTOMER, today).single()
        assertEquals(15000, late.amount)
        assertEquals(LocalDate.of(2027, 1, 6), late.oldestDue)
        assertEquals(4, late.daysLate)
    }

    @Test
    fun dueTodayAndPaidCreditsAreNotLate() {
        assertTrue(Ledger.overdue(listOf(sale(1, 10000, today)), Party.CUSTOMER, today).isEmpty())
        assertTrue(Ledger.overdue(listOf(sale(1, 10000, LocalDate.of(2027, 1, 5)), receipt(2, 99999)), Party.CUSTOMER, today).isEmpty())
    }

    @Test
    fun reminderHoldsNameAndAmounts() {
        val late = Ledger.Overdue("أحمد", 15000, LocalDate.of(2027, 1, 6), 4)
        val t = Ledger.reminderText("أحمد", 55000, late)
        assertTrue(t, "أحمد" in t && "550" in t && "150" in t && "06/01/2027" in t)
        assertFalse("الأجل" in Ledger.reminderText("أحمد", 55000, null))
    }

    @Test
    fun backupKeepsTrashAndRetiredKeys() {
        val active = sale(1, 10000, null).copy(id = 0)
        val gone = sale(2, 20000, null).copy(id = 0, importKey = "abc#1")
        val text = NoteParser.formatBackup(listOf(active), listOf(gone), listOf("old#1"))
        val r = NoteParser.parse(text, today)
        assertEquals(listOf(active), r.entries.map { it.copy(importKey = null) })
        assertEquals(listOf(gone.copy(importKey = null)), r.trashed.map { it.copy(importKey = null) })
        assertEquals(setOf("abc#1", "old#1"), r.retiredKeys)
        assertTrue(r.complete)
    }

    @Test
    fun cutOrDamagedBackupIsNotComplete() {
        val text = NoteParser.format(listOf(sale(1, 10000, null), sale(2, 20000, null)))
        assertTrue(NoteParser.parse(text, today).complete)
        assertFalse(NoteParser.parse(text.lines().take(3).joinToString("\n"), today).complete)
        assertFalse(NoteParser.parse(text.replace("| 200 |", "| ؟ |"), today).complete)
        assertFalse(NoteParser.parse("", today).complete)
    }

    @Test
    fun separatorInsideANameDoesNotBreakTheBackup() {
        val e = sale(1, 10000, null, name = "أحمد | البقال").copy(note = "سطر\nآخر")
        assertTrue(NoteParser.parse(NoteParser.format(listOf(e)), today).complete)
    }
}
