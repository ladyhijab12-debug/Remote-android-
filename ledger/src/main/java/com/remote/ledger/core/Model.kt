package com.remote.ledger.core

import java.time.LocalDate

/** Who the other side of an operation is. */
enum class Party { CUSTOMER, SUPPLIER, NONE }

/**
 * Kinds of operations. [code] is what is stored in the database and written in exports;
 * [label] is the word shown to the user (and understood by the parser).
 */
enum class TxType(val code: String, val label: String, val party: Party) {
    SALE("sale", "بيع", Party.CUSTOMER),
    PURCHASE("purchase", "شراء", Party.SUPPLIER),
    RECEIPT("receipt", "قبض", Party.CUSTOMER),
    PAYMENT("payment", "دفع", Party.SUPPLIER),
    EXPENSE("expense", "مصروف", Party.NONE);

    /** Sales and purchases can be partly on credit; the other kinds are always paid in full. */
    val canBeCredit: Boolean get() = this == SALE || this == PURCHASE

    companion object {
        fun fromCode(code: String): TxType = entries.first { it.code == code }
    }
}

/**
 * One operation. Money is in centimes (1 DH = 100).
 * - SALE / PURCHASE: [amount] is the total, [paid] what was paid on the spot; the rest is credit.
 * - RECEIPT: a customer paid back [amount] of their credit.
 * - PAYMENT: we paid [amount] of what we owe a supplier.
 * - EXPENSE: money spent ([name] is the category, may be empty).
 */
data class Entry(
    val id: Long = 0,
    val date: LocalDate,
    val type: TxType,
    val name: String,
    val amount: Long,
    val paid: Long,
    val note: String = "",
    val importKey: String? = null,
    /** When the unpaid part should be paid (sales and purchases on credit only). */
    val due: LocalDate? = null,
) {
    /** What this operation adds to the other party's balance (positive = they owe us / we owe them). */
    val creditChange: Long
        get() = when (type) {
            TxType.SALE, TxType.PURCHASE -> amount - paid
            TxType.RECEIPT, TxType.PAYMENT -> -amount
            TxType.EXPENSE -> 0
        }

    /** Cash in (+) or out (-) of the till. */
    val cashChange: Long
        get() = when (type) {
            TxType.SALE -> paid
            TxType.RECEIPT -> amount
            TxType.PURCHASE -> -paid
            TxType.PAYMENT, TxType.EXPENSE -> -amount
        }
}

object Money {
    /** 150050 -> "1 500,50" ; 150000 -> "1 500" (wrapped in left-to-right marks) */
    fun format(centimes: Long): String {
        val neg = centimes < 0
        val abs = kotlin.math.abs(centimes)
        val whole = abs / 100
        val cents = abs % 100
        val grouped = whole.toString().reversed().chunked(3).joinToString(" ").reversed()
        val s = if (cents == 0L) grouped else "$grouped,${cents.toString().padStart(2, '0')}"
        // Kept left-to-right as one block, so in Arabic text "8 880" is not shown as "880 8".
        return "$LTR_START${if (neg) "-$s" else s}$LTR_END"
    }

    /** Unicode "left-to-right isolate" marks around a number inside Arabic text. */
    const val LTR_START = "\u2066"
    const val LTR_END = "\u2069"

    /** Plain number for export files: 150050 -> "1500.5", 150000 -> "1500". */
    fun plain(centimes: Long): String {
        val neg = centimes < 0
        val abs = kotlin.math.abs(centimes)
        val whole = abs / 100
        val cents = abs % 100
        val s = when {
            cents == 0L -> "$whole"
            cents % 10 == 0L -> "$whole.${cents / 10}"
            else -> "$whole.${cents.toString().padStart(2, '0')}"
        }
        return if (neg) "-$s" else s
    }
}

/** Names are compared trimmed with single spaces, so "  أحمد   البقال" == "أحمد البقال". */
fun normalizeName(name: String): String = name.trim().replace(Regex("\\s+"), " ")
