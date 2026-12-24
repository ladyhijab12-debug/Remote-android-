package com.remote.swim.core

/** Reads a workout that a coach or an assistant wrote as text, in French, Arabic or English. */
object WorkoutText {
    /** [guessedRest] tells that the text gave no rest for some set, so that it has a usual one. */
    data class Parsed(val workout: Workout, val guessedRest: Boolean)

    private const val UNIT = """(?:m(?:[èe]tres?|eters?)?|متر|م)(?!\p{L})"""
    private const val SECONDS = """(?:secondes?|seconds?|sec|s|"|ثانية|ثواني|ث)(?!\p{L})"""
    private const val MINUTES = """(?:minutes?|min|mn|'|دقيقة|دقايق|د)(?!\p{L})"""
    private const val REST_WORD = """(?<!\p{L})(?:r[ée]cup(?:[ée]ration)?|repos|rest|r|الراحة|راحة)(?!\p{L})"""

    private val repeated = Regex("""(?<!\d)(\d{1,3})\s*[xX×✕*^]\s*(\d{2,5})(?!\d)(?:\s*$UNIT)?""")
    private val single = Regex("""(?<![\d:.,])(\d{2,5})\s*$UNIT""")
    private val nextSet = Regex("""\s*[+;]\s*(?=\d{1,3}\s*[xX×✕*^]\s*\d{2}|\d{3,5}\s*$UNIT)""")
    private val restAfterWord = Regex(
        """$REST_WORD[\s.:=]*(?:de\s+)?(?:(\d{1,2}):(\d{2})|(\d{1,2})\s*$MINUTES\s*(\d{1,2})?|(\d{1,3}))(?:\s*$SECONDS)?""",
        RegexOption.IGNORE_CASE,
    )
    private val restBeforeWord = Regex("""(?:avec\s+)?(\d{1,3})\s*$SECONDS\s*(?:de\s+)?$REST_WORD""", RegexOption.IGNORE_CASE)
    private val total = Regex("""(?<!\p{L})(?:distance\s+totale|total|المجموع|مجموع)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val focusLine = Regex("""^(?:نقطة التركيز[^:]*|focus|objectif|التركيز)\s*:\s*(.+)""", RegexOption.IGNORE_CASE)
    private val aside = Regex("""\(([^)]*)\)?""")
    private val bullet = Regex("""^(?:[-•–—>#]+|\*(?=\s)|\d{1,2}[.)](?=\s))\s*""")

    /** The round screen has room for a few words only. */
    private val kick = Regex("""battements?\s+(?:de\s+)?jambes?""", RegexOption.IGNORE_CASE)
    private val zones = listOf(
        Zone.SPRINT to Regex("""(?<!\p{L})(?:sprint|vite|rapide|سرعة|سريع)(?!\p{L})""", RegexOption.IGNORE_CASE),
        Zone.THRESHOLD to Regex("""(?<!\p{L})(?:seuil|threshold|css|عتبة)(?!\p{L})""", RegexOption.IGNORE_CASE),
        Zone.ENDURANCE to Regex("""(?<!\p{L})(?:endurance|تحمل)(?!\p{L})""", RegexOption.IGNORE_CASE),
    )

    private const val REST_BETWEEN = 15
    private const val REST_AFTER_ONE = 30
    private const val MAX_NAME = 40

    /** Null when there is no set in [text]. */
    fun parse(text: String): Parsed? {
        val sets = mutableListOf<SwimSet>()
        val guessed = mutableSetOf<Int>()
        var name = ""
        var focus = ""
        var remark = ""
        var openRemark = false

        for (line in lines(text)) {
            val totalAt = total.find(line)
            val focusMatch = focusLine.find(line)
            val parts = if (totalAt == null && focusMatch == null) line.split(nextSet) else emptyList()
            val found = parts.mapNotNull { part ->
                val plain = part.replace(aside, " ")
                (repeated.find(plain) ?: single.find(plain))?.let { plain to it }
            }
            when {
                focusMatch != null -> focus = focusMatch.groupValues[1].trim()
                found.isNotEmpty() -> {
                    for ((plain, match) in found) {
                        val rest = rest(plain)
                        val set = set(plain, match, rest) ?: continue
                        if (rest == null) guessed += sets.size
                        sets += set
                    }
                    openRemark = false
                    aside.find(line)?.takeIf { remark.isEmpty() }?.let {
                        remark = it.groupValues[1]
                        openRemark = !it.value.endsWith(")")
                    }
                }
                openRemark -> {
                    remark += " " + line.substringBefore(")")
                    openRemark = ")" !in line
                }
                sets.isEmpty() -> if (name.isEmpty()) {
                    name = tidy(if (totalAt != null) line.substring(0, totalAt.range.first) else line).takeIf { it.length <= MAX_NAME }.orEmpty()
                }
                // A rest on its own line belongs to the set above it.
                else -> rest(line)?.let {
                    sets[sets.lastIndex] = sets.last().copy(restSec = it)
                    guessed -= sets.lastIndex
                }
            }
        }
        if (sets.isEmpty()) return null
        val note = focus.ifEmpty { tidy(remark.replace(Regex("""^\s*objectif\s*:?""", RegexOption.IGNORE_CASE), "")) }
        return Parsed(Workout(name.ifEmpty { "حصة مكتوبة" }, note, sets), guessed.any { it != sets.lastIndex || sets[it].reps > 1 })
    }

    private fun lines(text: String) = text
        .map { if (it in '٠'..'٩') '0' + (it - '٠') else if (it == '’') '\'' else if (it == '\u00A0' || it == '\u202F' || it == '|') ' ' else it }
        .joinToString("").replace("**", "")
        .lines().map { it.trim().replace(bullet, "").trim() }.filter { it.isNotEmpty() }

    private fun set(plain: String, match: MatchResult, rest: Int?): SwimSet? {
        val numbers = match.groupValues.drop(1).map { it.toInt() }
        val reps = if (numbers.size == 2) numbers[0] else 1
        val distance = numbers.last()
        if (reps !in 1..100 || distance !in 1..10_000) return null
        fun label(s: String) = tidy(s.replace(restAfterWord, " ").replace(restBeforeWord, " ").replace(kick, "jambes"))
        val label = label(plain.substring(match.range.last + 1)).ifEmpty { label(plain.substring(0, match.range.first)) }
        return SwimSet(
            label.take(MAX_NAME).trim().ifEmpty { "سباحة" }, reps, distance,
            (rest ?: if (reps > 1) REST_BETWEEN else REST_AFTER_ONE).coerceIn(0, 3600),
            zones.firstOrNull { it.second.containsMatchIn(plain) }?.first ?: Zone.EASY,
        )
    }

    private fun rest(line: String): Int? {
        restBeforeWord.find(line)?.let { return it.groupValues[1].toInt() }
        val (m, s, minutes, more, seconds) = (restAfterWord.find(line) ?: return null).destructured
        return when {
            m.isNotEmpty() -> m.toInt() * 60 + s.toInt()
            minutes.isNotEmpty() -> minutes.toInt() * 60 + (more.toIntOrNull() ?: 0)
            else -> seconds.toInt()
        }
    }

    private fun tidy(s: String) = s.replace(Regex("""\s+"""), " ")
        .trim { it.isWhitespace() || it in ":;,.-–—·+*،" }
        .replace(Regex("""^(?:en|de)\s+""", RegexOption.IGNORE_CASE), "")
}

/** Seconds per 100 m to plan with: easy swimming, or a relaxed guess while the swimmer has no test result. */
fun planPace(cssSec: Int): Int = if (cssSec > 0) cssSec + 10 else 135

/** Roughly how long the workout takes when 100 m take [pace] seconds. */
fun Workout.estimateSec(pace: Int): Int =
    sets.sumOf { it.reps * (it.distance * pace / 100 + it.restSec) } - (sets.lastOrNull()?.restSec ?: 0)

/**
 * The same sets in the same order, each made shorter by about the same share, so that all of it takes
 * at most [seconds]. A workout that is short enough stays as it is.
 */
fun Workout.fitTo(seconds: Int, pace: Int): Workout {
    if (estimateSec(pace) <= seconds) return this
    // A single long swim gives up 100 m at a time, everything else a repetition.
    fun steps(s: SwimSet) = if (s.reps > 1) s.reps else if (s.distance % 100 == 0) s.distance / 100 else 1
    fun SwimSet.keep(n: Int) = if (reps > 1) copy(reps = n) else if (steps(this) > 1) copy(distance = n * 100) else this
    val kept = MutableList(sets.size) { 1 }
    fun fitted() = copy(sets = sets.mapIndexed { i, s -> s.keep(kept[i]) })
    while (true) {
        val next = sets.indices.filter { kept[it] < steps(sets[it]) }
            .sortedBy { kept[it].toDouble() / steps(sets[it]) }
            .firstOrNull {
                kept[it]++
                (fitted().estimateSec(pace) <= seconds).also { fits -> if (!fits) kept[it]-- }
            }
        if (next == null) return fitted()
    }
}
