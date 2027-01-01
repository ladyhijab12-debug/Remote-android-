package com.remote.ledger.core

import java.time.LocalDate

/** Totals and balances computed from the list of entries. */
object Ledger {

    data class Summary(
        val cash: Long,              // money in the till (all time)
        val customersOwe: Long,      // credit our customers still owe us
        val weOweSuppliers: Long,    // credit we still owe suppliers
        val sales: Long,             // in the chosen period
        val purchases: Long,
        val expenses: Long,
        val received: Long,          // customer credit paid back in the period
        val paidOut: Long,           // supplier credit paid in the period
    )

    data class Balance(val name: String, val party: Party, val balance: Long, val lastDate: LocalDate, val count: Int)

    data class StatementLine(val entry: Entry, val runningBalance: Long)

    fun summary(all: List<Entry>, from: LocalDate?, to: LocalDate?): Summary {
        val inPeriod = all.filter { (from == null || !it.date.isBefore(from)) && (to == null || !it.date.isAfter(to)) }
        fun sum(t: TxType) = inPeriod.filter { it.type == t }.sumOf { it.amount }
        return Summary(
            cash = all.sumOf { it.cashChange },
            customersOwe = all.filter { it.type.party == Party.CUSTOMER }.sumOf { it.creditChange },
            weOweSuppliers = all.filter { it.type.party == Party.SUPPLIER }.sumOf { it.creditChange },
            sales = sum(TxType.SALE),
            purchases = sum(TxType.PURCHASE),
            expenses = sum(TxType.EXPENSE),
            received = sum(TxType.RECEIPT),
            paidOut = sum(TxType.PAYMENT),
        )
    }

    /** One line per customer or supplier, biggest debt first. */
    fun balances(all: List<Entry>, party: Party): List<Balance> =
        all.filter { it.type.party == party }
            .groupBy { it.name }
            .map { (name, list) ->
                Balance(name, party, list.sumOf { it.creditChange }, list.maxOf { it.date }, list.size)
            }
            .sortedWith(compareByDescending<Balance> { it.balance }.thenByDescending { it.lastDate })

    /** What [name] should already have paid: [amount] is past its due date, the oldest since [oldestDue]. */
    data class Overdue(val name: String, val amount: Long, val oldestDue: LocalDate, val daysLate: Long)

    /** Who is late, longest delay first. Payments settle the oldest credit first. */
    fun overdue(all: List<Entry>, party: Party, today: LocalDate): List<Overdue> =
        all.filter { it.type.party == party }.groupBy { it.name }.mapNotNull { (name, list) ->
            var paidBack = -list.filter { it.creditChange < 0 }.sumOf { it.creditChange }
            var late = 0L
            var oldest: LocalDate? = null
            for (e in list.filter { it.creditChange > 0 }.sortedWith(compareBy<Entry> { it.date }.thenBy { it.id })) {
                val settled = minOf(paidBack, e.creditChange)
                paidBack -= settled
                val left = e.creditChange - settled
                val due = e.due ?: continue
                if (left > 0 && due.isBefore(today)) {
                    late += left
                    if (oldest == null || due.isBefore(oldest)) oldest = due
                }
            }
            oldest?.let { Overdue(name, late, it, java.time.temporal.ChronoUnit.DAYS.between(it, today)) }
        }.sortedWith(compareBy<Overdue> { it.oldestDue }.thenByDescending { it.amount })

    /** Polite message asking a customer to pay; the user reads it and sends it. */
    fun reminderText(name: String, balance: Long, late: Overdue?): String = buildString {
        appendLine("السلام عليكم $name،")
        appendLine("كنفكروك بلي الباقي عليك فالحساب هو ${Money.format(balance)} درهم.")
        if (late != null) {
            val d = late.oldestDue.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            appendLine("منهم ${Money.format(late.amount)} درهم فات الأجل ديالهم (من ${Money.LTR_START}$d${Money.LTR_END}).")
        }
        append("شكرا بزاف 🙏")
    }

    /** Operations of one customer/supplier, oldest first, with the balance after each. */
    fun statement(all: List<Entry>, name: String, party: Party): List<StatementLine> {
        var running = 0L
        return all.filter { it.name == name && it.type.party == party }
            .sortedWith(compareBy<Entry> { it.date }.thenBy { it.id })
            .map { running += it.creditChange; StatementLine(it, running) }
    }

    /** Text sent to a customer/supplier (WhatsApp, SMS…). */
    fun statementText(name: String, party: Party, lines: List<StatementLine>): String = buildString {
        appendLine("كشف الحساب: $name")
        for (l in lines) {
            val e = l.entry
            val what = when (e.type) {
                TxType.SALE, TxType.PURCHASE ->
                    "${e.type.label} ${Money.format(e.amount)}" +
                        (if (e.paid < e.amount) " (تخلّص ${Money.format(e.paid)})" else "")
                else -> "${e.type.label} ${Money.format(e.amount)}"
            }
            val note = if (e.note.isNotEmpty()) " — ${e.note}" else ""
            appendLine("${e.date}: $what$note ← الباقي ${Money.format(l.runningBalance)}")
        }
        val total = lines.lastOrNull()?.runningBalance ?: 0
        append(
            when {
                total == 0L -> "الحساب خالص ✅"
                party == Party.CUSTOMER -> "الباقي عليك: ${Money.format(total)} درهم"
                else -> "الباقي ليك: ${Money.format(total)} درهم"
            }
        )
    }
}
