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
