package com.remote.ledger.core

import java.security.MessageDigest
import java.time.LocalDate

/**
 * Reads the notes written in Claude. One operation per line, fields separated by `|`
 * (a Markdown table works too):
 *
 *     التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة
 *     2026-12-09 | بيع | أحمد | 500 | 200 | 10 قراعي زيت
 *
 * Date may be empty (today), `dd/MM/yyyy`, `dd/MM` or `yyyy-MM-dd`.
 * "المدفوع" may be empty (= paid in full), a number, or "كريدي" (= nothing paid).
 */
object NoteParser {

    data class Line(val lineNumber: Int, val entry: Entry)
    data class Error(val lineNumber: Int, val text: String, val message: String)

    /**
     * [trashed] and [retiredKeys] are only found in backups: deleted operations, and the keys of
     * operations that were deleted or edited, so an old note does not bring them back.
     * [expected] is the number of operations the header of a backup announces.
     */
    data class Result(
        val lines: List<Line>,
        val errors: List<Error>,
        val trashed: List<Entry> = emptyList(),
        val retiredKeys: Set<String> = emptySet(),
        val expected: Int? = null,
    ) {
        /** True if this is a whole backup: nothing missing and nothing unreadable. */
        val complete: Boolean get() = errors.isEmpty() && expected == lines.size

        val entries: List<Entry> get() = lines.map { it.entry }
    }

    private val typeWords: Map<String, TxType> = buildMap {
        fun put(t: TxType, vararg words: String) = words.forEach { put(normalizeWord(it), t) }
        put(TxType.SALE, "بيع", "بيعة", "بعت", "مبيعات", "vente", "ventes", "sale", "sell", "sold")
        put(TxType.PURCHASE, "شراء", "شرا", "شريت", "مشتريات", "سلعة", "achat", "achats", "purchase", "buy", "bought")
        put(TxType.RECEIPT, "قبض", "قبضت", "خلاص زبون", "خلاص من زبون", "خلاص الزبون", "خلصني", "رجوع كريدي",
            "دخل", "encaissement", "versement", "versement client", "reglement client", "receipt", "received")
        put(TxType.PAYMENT, "دفع", "دفعت", "خلصت", "خلاص فورنيسور", "خلاص للفورنيسور", "خلاص الفورنيسور",
            "paiement", "paiement fournisseur", "reglement fournisseur", "payment", "paid")
        put(TxType.EXPENSE, "مصروف", "مصاريف", "مصروف عام", "depense", "dépense", "depenses", "dépenses",
            "charge", "charges", "expense", "expenses")
    }

    private val creditWords = setOf("كريدي", "كريديت", "بالكريدي", "دين", "بالدين", "لا", "والو", "0",
        "credit", "crédit", "non")
    private val fullWords = setOf("كامل", "كاش", "خالص", "نقدا", "cash", "oui", "full", "tout")

    fun parse(text: String, today: LocalDate): Result {
        val lines = mutableListOf<Line>()
        val errors = mutableListOf<Error>()
        val seen = HashMap<String, Int>()
        val trashed = mutableListOf<Entry>()
        val retired = mutableSetOf<String>()
        var expected: Int? = null

        text.lines().forEachIndexed { index, raw ->
            val lineNumber = index + 1
            val line = raw.trim()
            if (line.startsWith("#")) {
                when {
                    line.startsWith(HEADER) ->
                        expected = Regex("\\d+").find(line)?.value?.toIntOrNull()
                    line.startsWith(RETIRED) ->
                        retired += line.removePrefix(RETIRED).split(' ').filter { it.isNotEmpty() }
                    line.startsWith(TRASHED) -> splitFields(line.removePrefix(TRASHED))?.let {
                        try {
                            trashed += parseFields(it, today)
                        } catch (e: IllegalArgumentException) {
                            errors += Error(lineNumber, line, e.message ?: "سطر غير مفهوم")
                        }
                    }
                }
                return@forEachIndexed
            }
            val fields = splitFields(raw) ?: return@forEachIndexed
            try {
                val entry = parseFields(fields, today)
                val base = keyOf(entry)
                val occurrence = seen.merge(base, 1, Int::plus)!!
                lines += Line(lineNumber, entry.copy(importKey = "$base#$occurrence"))
            } catch (e: IllegalArgumentException) {
                errors += Error(lineNumber, raw.trim(), e.message ?: "سطر غير مفهوم")
            }
        }
        return Result(lines, errors, trashed, retired, expected)
    }

    /** Fields of a data line, or null for lines that are not operations (empty, comments, headers, table rules). */
    internal fun splitFields(raw: String): List<String>? {
        var line = raw.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return null
        line = line.removePrefix("-").removePrefix("*").trim()
        val sep = when {
            '|' in line -> '|'
            '\t' in line -> '\t'
            ';' in line -> ';'
            else -> return null // free text, not an operation line
        }
        var parts = line.split(sep).map { it.trim() }
        if (sep == '|') {
            if (parts.firstOrNull() == "") parts = parts.drop(1)
            if (parts.lastOrNull() == "") parts = parts.dropLast(1)
        }
        if (parts.all { it.isEmpty() || it.all { c -> c == '-' || c == ':' || c == ' ' } }) return null
        val first2 = parts.take(2).joinToString(" ").lowercase()
        if ("النوع" in first2 || "التاريخ" in first2 || "type" in first2 || "date" in first2) return null
        return parts
    }

    private fun parseFields(fields: List<String>, today: LocalDate): Entry {
        // "بيع | أحمد | 100" — the date was left out altogether.
        val f = if (fields.isNotEmpty() && typeWords.containsKey(normalizeWord(fields[0]))) listOf("") + fields else fields
        if (f.size < 4) throw IllegalArgumentException("خاص على الأقل: التاريخ | النوع | الاسم | المبلغ")
        val date = parseDate(f[0], today)
        val type = typeWords[normalizeWord(f[1])]
            ?: throw IllegalArgumentException("النوع «${f[1]}» ما مفهومش (بيع، شراء، قبض، دفع، مصروف)")
        var name = normalizeName(f[2])
        val amount = parseAmount(f[3]) ?: throw IllegalArgumentException("المبلغ «${f[3]}» ماشي رقم")
        if (amount <= 0) throw IllegalArgumentException("المبلغ خاصو يكون أكبر من 0")
        val paidField = f.getOrElse(4) { "" }
        val paid = if (!type.canBeCredit) amount else parsePaid(paidField, amount)
        if (paid < 0 || paid > amount) throw IllegalArgumentException("المدفوع ($paidField) أكبر من المبلغ")
        var extra = f.drop(5).filter { it.isNotEmpty() }
        val due = extra.lastOrNull()?.takeIf { it.startsWith(DUE) }?.let { parseDate(it.removePrefix(DUE).ifBlank { "?" }, today) }
        if (due != null) extra = extra.dropLast(1)
        val note = extra.joinToString(" | ")

        if (name.isEmpty()) {
            name = when {
                type == TxType.EXPENSE -> ""
                type == TxType.SALE && paid == amount -> "زبون عابر"
                type == TxType.PURCHASE && paid == amount -> "فورنيسور عابر"
                type.canBeCredit -> throw IllegalArgumentException("فيها كريدي وما فيهاش اسم")
                else -> throw IllegalArgumentException("خاص الاسم ديال لي خلّص / تخلّص")
            }
        }
        return Entry(date = date, type = type, name = name, amount = amount, paid = paid, note = note,
            due = due.takeIf { type.canBeCredit && paid < amount })
    }

    private fun parsePaid(field: String, amount: Long): Long {
        val w = normalizeWord(field)
        if (w.isEmpty() || w in fullWords) return amount
        if (w in creditWords) return 0
        return parseAmount(field) ?: throw IllegalArgumentException("المدفوع «$field» ماشي رقم")
    }

    internal fun parseDate(field: String, today: LocalDate): LocalDate {
        val s = toLatinDigits(field).trim()
        if (s.isEmpty() || s == "اليوم" || s.equals("today", true) || s.equals("aujourd'hui", true)) return today
        if (s == "البارح" || s == "أمس" || s.equals("hier", true) || s.equals("yesterday", true)) return today.minusDays(1)
        val nums = Regex("\\d+").findAll(s).map { it.value }.toList()
        try {
            return when {
                nums.size == 3 && nums[0].length == 4 -> LocalDate.of(nums[0].toInt(), nums[1].toInt(), nums[2].toInt())
                nums.size == 3 -> {
                    val y = nums[2].toInt().let { if (it < 100) 2000 + it else it }
                    LocalDate.of(y, nums[1].toInt(), nums[0].toInt())
                }
                nums.size == 2 -> LocalDate.of(today.year, nums[1].toInt(), nums[0].toInt())
                else -> throw IllegalArgumentException()
            }
        } catch (e: Exception) {
            throw IllegalArgumentException("التاريخ «$field» ما مفهومش (مثلا 09/12/2026)")
        }
    }

    /** "1 500,50 درهم" -> 150050 ; "١٢٠٠" -> 120000 ; "1,500" -> 150000. Null if no number. */
    internal fun parseAmount(field: String): Long? {
        var s = toLatinDigits(field).replace(Regex("[^0-9.,\\-]"), "")
        if (s.isEmpty() || s.none { it.isDigit() }) return null
        val neg = s.startsWith("-")
        s = s.replace("-", "")
        val lastSep = maxOf(s.lastIndexOf('.'), s.lastIndexOf(','))
        val (intPart, decPart) =
            if (lastSep >= 0 && s.length - lastSep - 1 in 1..2) s.substring(0, lastSep) to s.substring(lastSep + 1)
            else s to ""
        val whole = intPart.filter { it.isDigit() }.ifEmpty { "0" }.toLongOrNull() ?: return null
        val cents = decPart.padEnd(2, '0').toLong()
        val v = whole * 100 + cents
        return if (neg) -v else v
    }

    private fun toLatinDigits(s: String): String = buildString {
        for (c in s) append(
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                '٫' -> '.'
                '٬' -> ','
                else -> c
            }
        )
    }

    private fun normalizeWord(s: String): String =
        s.trim().lowercase().replace(Regex("\\s+"), " ")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace("é", "e").replace("è", "e")

    /** Same operation -> same key, whatever the formatting, so importing a note twice adds nothing. */
    fun keyOf(e: Entry): String {
        val s = listOf(e.date, e.type.code, e.name, e.amount, e.paid, e.note).joinToString("|")
        val d = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        return d.take(12).joinToString("") { "%02x".format(it) }
    }

    /** Writes entries in the format [parse] reads, for backups and sharing. */
    fun format(entries: List<Entry>): String = buildString {
        appendLine("# حساباتي — ${entries.size} عملية")
        appendLine("التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة")
        for (e in entries) appendLine(formatLine(e))
    }

    private fun formatLine(e: Entry): String {
        val paid = if (e.type.canBeCredit) Money.plain(e.paid) else ""
        val fields = listOf(e.date, e.type.label, e.name.replace('|', '/'), Money.plain(e.amount), paid, e.note.replace('\n', ' '))
        return (if (e.due != null) fields + "$DUE${e.due}" else fields).joinToString(" | ")
    }

    /** [format], followed by what older versions of the app skip as comments. */
    fun formatBackup(active: List<Entry>, trashed: List<Entry>, retiredKeys: Collection<String>): String = buildString {
        append(format(active))
        for (e in trashed) appendLine("$TRASHED ${formatLine(e)}")
        // Keys ending in #1 are worked out again from the lines; the others would be lost.
        val keys = retiredKeys + trashed.mapNotNull { it.importKey } +
            active.mapNotNull { it.importKey }.filter { !it.endsWith("#1") }
        keys.distinct().chunked(50).forEach { appendLine("$RETIRED ${it.joinToString(" ")}") }
    }

    private const val HEADER = "# حساباتي —"
    private const val TRASHED = "# سلة |"
    private const val RETIRED = "# مفاتيح:"
    private const val DUE = "أجل:"

    /** Text to give Claude once, so it writes the notes in a form this app understands. */
    const val CLAUDE_INSTRUCTIONS = """من دابا، كل مرة نقول ليك شي عملية ديال البيع ولا الشرا ولا الكريدي، سجّلها ليا فسطر بهاد الشكل بالضبط:

التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة

- التاريخ: 09/12/2026 (ولا خليه خاوي إلا كان اليوم)
- النوع: وحدة من هادو فقط: بيع، شراء، قبض، دفع، مصروف
  • بيع = بعت لزبون
  • شراء = شريت من فورنيسور
  • قبض = زبون خلّصني من الكريدي ديالو
  • دفع = خلّصت فورنيسور من الكريدي لي عندو عليا
  • مصروف = كرا، ضو، نقل، خدامة… (الاسم = نوع المصروف)
- الاسم: سمية الزبون ولا الفورنيسور، ديما بنفس الطريقة
- المبلغ: المبلغ الكامل بالدرهم، غير الرقم
- المدفوع (غير للبيع والشراء): شحال تخلّص دابا. خليه خاوي إلا تخلّص كامل، وكتب كريدي إلا ما تخلّص والو
- ملاحظة: السلعة والكمية ولا أي تفصيل
- الأجل (اختياري): إلا قلت ليك فوقاش غادي يتخلّص الكريدي، زيد فاللخر | أجل:15/01/2027

مثال:
09/12/2026 | بيع | أحمد البقال | 1200 | 500 | 20 قرعة زيت
09/12/2026 | شراء | شركة النور | 8000 | كريدي | 4 صناديق
10/12/2026 | قبض | أحمد البقال | 300 |  |
10/12/2026 | مصروف | كرا المحل | 2500 |  |

ملي نقول ليك «عطيني الملاحظات»، عطيني غير السطور بهاد الشكل، بلا حتى شي كلام آخر، باش نلصقهم فالتطبيق ديال حساباتي."""
}
